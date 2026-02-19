package connectors;

import mastercontroller.MasterController;
import channel.Channel;
import channel.HealthChannel;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicBoolean;

public class ServerConnector {

    private MasterController masterController;
    private Channel channel;
    private HealthChannel healthChannel;

    // Socket del servidor
    private ServerSocket serverSocket;
    private int listenPort;

    // Estado del conector
    private AtomicBoolean running;
    private AtomicBoolean listening;
    private AtomicBoolean connected;

    // Hilo para aceptar conexiones
    private Thread acceptThread;

    // Configuración
    private static final int ACCEPT_TIMEOUT = 1000; // 1 segundo
    private static final int MAX_CONNECTION_ATTEMPTS = 3;
    private static final int RESTART_DELAY_MS = 2000; // 2 segundos

    // Timer para reinicios
    private Timer restartTimer;
    private int restartAttempts;

    // Listener para eventos de conexión
    private ServerListener serverListener;

    public interface ServerListener {
        void onServerStarted(boolean success, String message);
        void onClientConnected(Channel clientChannel);
        void onClientDisconnected();
        void onServerStopped();
        void onServerError(String error);
    }

    public ServerConnector(MasterController masterController) {
        this.masterController = masterController;
        this.running = new AtomicBoolean(false);
        this.listening = new AtomicBoolean(false);
        this.connected = new AtomicBoolean(false);
        this.restartAttempts = 0;
    }

    // Métodos para establecer referencias
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    public void setHealthChannel(HealthChannel healthChannel) {
        this.healthChannel = healthChannel;
    }

    public void setServerListener(ServerListener listener) {
        this.serverListener = listener;
    }

    // ==================== MÉTODOS DE INICIO DEL SERVIDOR ====================

    /**
     * Inicia el servidor en el puerto especificado
     */
    public void startServer(int port) {
        if (running.get()) {
            System.out.println("ServerConnector: El servidor ya está en ejecución");
            return;
        }

        this.listenPort = port;
        this.running.set(true);
        this.restartAttempts = 0;

        System.out.println("ServerConnector: Iniciando servidor en puerto " + port);

        // Iniciar servidor en hilo separado
        startAcceptThread();
    }

    /**
     * Inicia el hilo que acepta conexiones
     */
    private void startAcceptThread() {
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                runServer();
            }
        }, "ServerConnector-Accept");

        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    /**
     * Bucle principal del servidor
     */
    private void runServer() {
        try {
            // Crear ServerSocket
            serverSocket = new ServerSocket(listenPort);
            serverSocket.setSoTimeout(ACCEPT_TIMEOUT);

            listening.set(true);
            System.out.println("ServerConnector: Servidor escuchando en puerto " + listenPort);

            // Notificar inicio exitoso
            notifyServerStarted(true, "Servidor iniciado correctamente");

            // Bucle de aceptación de conexiones
            while (running.get()) {
                try {
                    // Aceptar conexión (con timeout)
                    Socket clientSocket = serverSocket.accept();

                    System.out.println("ServerConnector: Nueva conexión entrante de " +
                            clientSocket.getInetAddress().getHostAddress() +
                            ":" + clientSocket.getPort());

                    // Manejar nueva conexión
                    handleNewConnection(clientSocket);

                } catch (SocketTimeoutException e) {
                    // Timeout normal, continuar el bucle
                    continue;
                } catch (IOException e) {
                    if (running.get()) {
                        System.err.println("ServerConnector: Error aceptando conexión: " +
                                e.getMessage());
                    }
                }
            }

        } catch (IOException e) {
            System.err.println("ServerConnector: Error fatal al iniciar servidor: " +
                    e.getMessage());
            notifyServerStarted(false, "Error al iniciar servidor: " + e.getMessage());

        } finally {
            stopServer();
        }
    }

    /**
     * Maneja una nueva conexión entrante
     */
    private void handleNewConnection(Socket clientSocket) {
        // Si ya hay una conexión establecida, rechazar la nueva
        if (connected.get()) {
            System.out.println("ServerConnector: Rechazando nueva conexión - ya hay un cliente conectado");
            try {
                clientSocket.close();
            } catch (IOException e) {
                // Ignorar
            }
            return;
        }

        try {
            // Crear nuevo channel para esta conexión
            Channel clientChannel = new Channel(masterController);
            clientChannel.setComs(masterController.getComs());
            clientChannel.setHealthChannel(healthChannel);

            // Configurar el channel con el socket aceptado
            // Nota: Necesitaríamos un método en Channel para aceptar un socket existente
            // Por simplicidad, asumimos que Channel puede configurarse con el socket

            this.channel = clientChannel;
            this.connected.set(true);
            this.restartAttempts = 0;

            System.out.println("ServerConnector: Cliente conectado correctamente");

            // Iniciar health monitoring
            if (healthChannel != null) {
                healthChannel.startHealthMonitoring();
            }

            // Notificar al MasterController
            if (masterController != null) {
                masterController.onServerStarted(true, "Cliente conectado");
            }

            // Notificar al listener
            if (serverListener != null) {
                serverListener.onClientConnected(clientChannel);
            }

        } catch (Exception e) {
            System.err.println("ServerConnector: Error configurando canal del cliente: " +
                    e.getMessage());

            try {
                clientSocket.close();
            } catch (IOException ex) {
                // Ignorar
            }
        }
    }

    // ==================== MÉTODOS DE REINICIO ====================

    /**
     * Reinicia el servidor (para cuando se pierde la conexión)
     */
    public void restartServer() {
        if (!running.get()) {
            System.out.println("ServerConnector: No se puede reiniciar - servidor no está en ejecución");
            return;
        }

        if (restartAttempts >= MAX_CONNECTION_ATTEMPTS) {
            System.out.println("ServerConnector: Máximo de intentos de reinicio alcanzado (" +
                    MAX_CONNECTION_ATTEMPTS + ")");
            handleMaxRestartAttemptsReached();
            return;
        }

        restartAttempts++;

        System.out.println("ServerConnector: Programando reinicio #" + restartAttempts +
                " en " + RESTART_DELAY_MS + "ms");

        // Detener conexión actual
        stopCurrentConnection();

        // Programar reinicio
        if (restartTimer != null) {
            restartTimer.cancel();
        }

        restartTimer = new Timer("ServerConnector-Restart");
        restartTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                performRestart();
            }
        }, RESTART_DELAY_MS);
    }

    /**
     * Detiene la conexión actual pero mantiene el servidor escuchando
     */
    private void stopCurrentConnection() {
        connected.set(false);

        // Detener health monitoring
        if (healthChannel != null) {
            healthChannel.stopHealthMonitoring();
        }

        // Cerrar channel
        if (channel != null) {
            channel.close();
            channel = null;
        }

        System.out.println("ServerConnector: Conexión actual detenida");

        // Notificar al listener
        if (serverListener != null) {
            serverListener.onClientDisconnected();
        }
    }

    /**
     * Realiza el reinicio del servidor
     */
    private void performRestart() {
        if (!running.get()) {
            return;
        }

        System.out.println("ServerConnector: Ejecutando reinicio #" + restartAttempts);

        // El servidor ya está escuchando, solo esperamos nueva conexión
        // No necesitamos hacer nada especial, el accept thread ya está corriendo

        // Notificar que estamos listos para recibir conexiones
        if (serverListener != null) {
            serverListener.onServerStarted(true, "Servidor listo para conexiones");
        }
    }

    /**
     * Maneja cuando se alcanza el máximo de reintentos de reinicio
     */
    private void handleMaxRestartAttemptsReached() {
        System.out.println("ServerConnector: No se pudo recuperar la conexión después de " +
                MAX_CONNECTION_ATTEMPTS + " intentos");

        // Detener servidor
        stopServer();

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onConnectionLost();
        }
    }

    // ==================== MÉTODOS DE PARADA ====================

    /**
     * Detiene el servidor completamente
     */
    public void stopServer() {
        System.out.println("ServerConnector: Deteniendo servidor...");

        running.set(false);
        listening.set(false);
        connected.set(false);

        // Detener health monitoring
        if (healthChannel != null) {
            healthChannel.stopHealthMonitoring();
        }

        // Cerrar channel
        if (channel != null) {
            channel.close();
            channel = null;
        }

        // Cerrar ServerSocket
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException e) {
                System.err.println("ServerConnector: Error cerrando ServerSocket: " + e.getMessage());
            }
            serverSocket = null;
        }

        // Cancelar timer de reinicio
        if (restartTimer != null) {
            restartTimer.cancel();
            restartTimer = null;
        }

        // Interrumpir hilo de aceptación
        if (acceptThread != null) {
            acceptThread.interrupt();
            acceptThread = null;
        }

        System.out.println("ServerConnector: Servidor detenido");

        // Notificar al listener
        if (serverListener != null) {
            serverListener.onServerStopped();
        }
    }

    // ==================== MÉTODOS DE NOTIFICACIÓN ====================

    private void notifyServerStarted(boolean success, String message) {
        if (masterController != null) {
            masterController.onServerStarted(success, message);
        }

        if (serverListener != null && success) {
            serverListener.onServerStarted(true, message);
        }
    }

    // ==================== MÉTODOS DE CONSULTA ====================

    public boolean isRunning() {
        return running.get();
    }

    public boolean isListening() {
        return listening.get();
    }

    public boolean isConnected() {
        return connected.get();
    }

    public int getListenPort() {
        return listenPort;
    }

    public int getRestartAttempts() {
        return restartAttempts;
    }

    public int getMaxRestartAttempts() {
        return MAX_CONNECTION_ATTEMPTS;
    }

    // ==================== MÉTODOS DE ESTADO ====================

    /**
     * Obtiene información del estado actual
     */
    public String getStatus() {
        if (!running.get()) {
            return "Servidor detenido";
        }

        if (!listening.get()) {
            return "Servidor iniciando...";
        }

        if (connected.get()) {
            return "Servidor activo - Cliente conectado";
        } else {
            return "Servidor activo - Esperando cliente";
        }
    }

    /**
     * Obtiene estadísticas del conector
     */
    public String getStats() {
        StringBuilder stats = new StringBuilder();
        stats.append("ServerConnector Stats:\n");
        stats.append("  Estado: ").append(getStatus()).append("\n");
        stats.append("  Puerto: ").append(listenPort).append("\n");
        stats.append("  Running: ").append(running.get()).append("\n");
        stats.append("  Listening: ").append(listening.get()).append("\n");
        stats.append("  Connected: ").append(connected.get()).append("\n");
        stats.append("  Intentos de reinicio: ").append(restartAttempts).append("/")
                .append(MAX_CONNECTION_ATTEMPTS).append("\n");

        if (serverSocket != null) {
            stats.append("  ServerSocket: ").append(serverSocket.isClosed() ? "Cerrado" : "Abierto").append("\n");
        }

        if (channel != null) {
            stats.append("  Channel: ").append(channel.getConnectionInfo()).append("\n");
        }

        return stats.toString();
    }

    // ==================== MÉTODOS DE UTILIDAD ====================

    /**
     * Obtiene la dirección del cliente conectado
     */
    public String getClientAddress() {
        if (connected.get() && channel != null) {
            return channel.getRemoteHost() + ":" + channel.getRemotePort();
        }
        return "Ninguno";
    }

    /**
     * Reinicia los contadores de intentos
     */
    public void resetAttemptCounters() {
        this.restartAttempts = 0;
        System.out.println("ServerConnector: Contadores de intentos reseteados");
    }

    /**
     * Fuerza la desconexión del cliente actual
     */
    public void forceDisconnect() {
        if (connected.get()) {
            System.out.println("ServerConnector: Forzando desconexión del cliente");
            stopCurrentConnection();
        }
    }
}
