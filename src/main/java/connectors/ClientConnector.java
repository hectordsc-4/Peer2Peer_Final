package connectors;

import mastercontroller.MasterController;
import channel.Channel;
import channel.HealthChannel;

import java.util.Timer;
import java.util.TimerTask;

public class ClientConnector {

    private MasterController masterController;
    private Channel channel;
    private HealthChannel healthChannel;

    // Estado del conector
    private boolean connecting;
    private boolean connected;
    private int connectionAttempts;
    private String serverHost;
    private int serverPort;

    // Configuración de reintentos
    private static final int MAX_RECONNECT_ATTEMPTS = 5;
    private static final int RECONNECT_DELAY_MS = 2000; // 2 segundos
    private static final int INITIAL_RECONNECT_DELAY = 1000; // 1 segundo

    // Timer para reintentos de conexión
    private Timer reconnectTimer;
    private int currentReconnectAttempt;

    // Listener para eventos de conexión
    private ConnectionListener connectionListener;

    public interface ConnectionListener {
        void onConnectionEstablished();
        void onConnectionFailed(String reason);
        void onReconnecting(int attempt, int maxAttempts);
    }

    public ClientConnector(MasterController masterController) {
        this.masterController = masterController;
        this.connecting = false;
        this.connected = false;
        this.connectionAttempts = 0;
        this.currentReconnectAttempt = 0;
    }

    // Métodos para establecer referencias
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    public void setHealthChannel(HealthChannel healthChannel) {
        this.healthChannel = healthChannel;
    }

    public void setConnectionListener(ConnectionListener listener) {
        this.connectionListener = listener;
    }

    // ==================== MÉTODOS DE CONEXIÓN ====================

    /**
     * Inicia la conexión al servidor
     */
    public void connect(String host, int port) {
        if (connecting || connected) {
            System.out.println("ClientConnector: Ya " + (connected ? "conectado" : "conectando"));
            return;
        }

        this.serverHost = host;
        this.serverPort = port;
        this.connecting = true;
        this.connectionAttempts++;
        this.currentReconnectAttempt = 0;

        System.out.println("ClientConnector: Iniciando conexión a " + host + ":" + port +
                " (Intento #" + connectionAttempts + ")");

        // Realizar conexión en un hilo separado para no bloquear
        new Thread(new Runnable() {
            @Override
            public void run() {
                attemptConnection();
            }
        }, "ClientConnector-Connect").start();
    }

    /**
     * Intenta establecer la conexión
     */
    private void attemptConnection() {
        try {
            // Crear channel si no existe
            if (channel == null) {
                channel = new Channel(masterController);
                channel.setComs(masterController.getComs());
                channel.setHealthChannel(healthChannel);
            }

            // Intentar conectar
            boolean success = channel.connectAsClient(serverHost, serverPort);

            if (success) {
                handleConnectionSuccess();
            } else {
                handleConnectionFailure("No se pudo conectar al servidor");
            }

        } catch (Exception e) {
            handleConnectionFailure("Error durante conexión: " + e.getMessage());
        }
    }

    /**
     * Maneja una conexión exitosa
     */
    private void handleConnectionSuccess() {
        this.connected = true;
        this.connecting = false;
        this.currentReconnectAttempt = 0;

        System.out.println("ClientConnector: CONECTADO a " + serverHost + ":" + serverPort);

        // Iniciar health monitoring
        if (healthChannel != null) {
            healthChannel.startHealthMonitoring();
        }

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onClientConnected(true, "Conexión exitosa");
        }

        // Notificar al listener
        if (connectionListener != null) {
            connectionListener.onConnectionEstablished();
        }
    }

    /**
     * Maneja una falla de conexión
     */
    private void handleConnectionFailure(String reason) {
        this.connected = false;
        this.connecting = false;

        System.out.println("ClientConnector: Falló conexión - " + reason);

        // Cerrar channel si existe
        if (channel != null) {
            channel.close();
        }

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onClientConnected(false, reason);
        }

        // Notificar al listener
        if (connectionListener != null) {
            connectionListener.onConnectionFailed(reason);
        }
    }

    // ==================== MÉTODOS DE RECONEXIÓN ====================

    /**
     * Inicia el proceso de reconexión
     */
    public void reconnect() {
        if (connected) {
            System.out.println("ClientConnector: Ya está conectado, no es necesario reconectar");
            return;
        }

        if (connecting) {
            System.out.println("ClientConnector: Ya está en proceso de conexión");
            return;
        }

        if (currentReconnectAttempt >= MAX_RECONNECT_ATTEMPTS) {
            System.out.println("ClientConnector: Máximo de reintentos alcanzado (" +
                    MAX_RECONNECT_ATTEMPTS + ")");
            handleMaxReconnectAttemptsReached();
            return;
        }

        currentReconnectAttempt++;

        System.out.println("ClientConnector: Programando reconexión #" + currentReconnectAttempt +
                " en " + getReconnectDelay() + "ms");

        // Notificar al listener
        if (connectionListener != null) {
            connectionListener.onReconnecting(currentReconnectAttempt, MAX_RECONNECT_ATTEMPTS);
        }

        // Programar reintento
        if (reconnectTimer != null) {
            reconnectTimer.cancel();
        }

        reconnectTimer = new Timer("ClientConnector-Reconnect");
        reconnectTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                performReconnection();
            }
        }, getReconnectDelay());
    }

    /**
     * Obtiene el delay para el siguiente reintento (aumenta progresivamente)
     */
    private long getReconnectDelay() {
        // Delay exponencial: 1s, 2s, 4s, 8s...
        return INITIAL_RECONNECT_DELAY * (long) Math.pow(2, currentReconnectAttempt - 1);
    }

    /**
     * Realiza el intento de reconexión
     */
    private void performReconnection() {
        if (connected) {
            return;
        }

        System.out.println("ClientConnector: Ejecutando reconexión #" + currentReconnectAttempt);

        // Cerrar channel anterior si existe
        if (channel != null) {
            channel.close();
        }

        // Intentar conectar nuevamente
        connecting = true;
        attemptConnection();
    }

    /**
     * Maneja cuando se alcanza el máximo de reintentos
     */
    private void handleMaxReconnectAttemptsReached() {
        System.out.println("ClientConnector: No se pudo reconectar después de " +
                MAX_RECONNECT_ATTEMPTS + " intentos");

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onConnectionLost();
        }

        // Resetear estado
        reset();
    }

    // ==================== MÉTODOS DE DESCONEXIÓN ====================

    /**
     * Desconecta del servidor
     */
    public void disconnect() {
        System.out.println("ClientConnector: Desconectando...");

        // Detener health monitoring
        if (healthChannel != null) {
            healthChannel.stopHealthMonitoring();
        }

        // Cerrar channel
        if (channel != null) {
            channel.close();
        }

        // Cancelar reintentos pendientes
        if (reconnectTimer != null) {
            reconnectTimer.cancel();
            reconnectTimer = null;
        }

        reset();

        System.out.println("ClientConnector: Desconectado");
    }

    /**
     * Resetea el estado del conector
     */
    private void reset() {
        this.connected = false;
        this.connecting = false;
        this.currentReconnectAttempt = 0;
    }

    // ==================== MÉTODOS DE CONFIGURACIÓN ====================

    /**
     * Configura el servidor al que conectarse
     */
    public void setServerInfo(String host, int port) {
        this.serverHost = host;
        this.serverPort = port;
    }

    /**
     * Cambia el número máximo de reintentos
     */
    public void setMaxReconnectAttempts(int maxAttempts) {
        // Nota: MAX_RECONNECT_ATTEMPTS es final, no se puede cambiar
        // Este método podría implementarse si se cambia a variable
    }

    // ==================== MÉTODOS DE CONSULTA ====================

    public boolean isConnecting() {
        return connecting;
    }

    public boolean isConnected() {
        return connected;
    }

    public String getServerHost() {
        return serverHost;
    }

    public int getServerPort() {
        return serverPort;
    }

    public int getConnectionAttempts() {
        return connectionAttempts;
    }

    public int getCurrentReconnectAttempt() {
        return currentReconnectAttempt;
    }

    public int getMaxReconnectAttempts() {
        return MAX_RECONNECT_ATTEMPTS;
    }

    // ==================== MÉTODOS DE ESTADO ====================

    /**
     * Obtiene información del estado actual
     */
    public String getStatus() {
        if (connected) {
            return "Conectado a " + serverHost + ":" + serverPort;
        } else if (connecting) {
            return "Conectando a " + serverHost + ":" + serverPort + "...";
        } else if (currentReconnectAttempt > 0) {
            return "Reconectando (" + currentReconnectAttempt + "/" + MAX_RECONNECT_ATTEMPTS + ")";
        } else {
            return "Desconectado";
        }
    }

    /**
     * Obtiene estadísticas del conector
     */
    public String getStats() {
        StringBuilder stats = new StringBuilder();
        stats.append("ClientConnector Stats:\n");
        stats.append("  Estado: ").append(getStatus()).append("\n");
        stats.append("  Intentos de conexión: ").append(connectionAttempts).append("\n");
        stats.append("  Reintentos actuales: ").append(currentReconnectAttempt).append("\n");
        stats.append("  Máx reintentos: ").append(MAX_RECONNECT_ATTEMPTS).append("\n");
        stats.append("  Servidor: ").append(serverHost).append(":").append(serverPort).append("\n");

        if (channel != null) {
            stats.append("  Channel: ").append(channel.getConnectionInfo()).append("\n");
        }

        return stats.toString();
    }

    // ==================== MÉTODOS DE UTILIDAD ====================

    /**
     * Reinicia los contadores de intentos
     */
    public void resetAttemptCounters() {
        this.connectionAttempts = 0;
        this.currentReconnectAttempt = 0;
        System.out.println("ClientConnector: Contadores de intentos reseteados");
    }

    /**
     * Fuerza una verificación de conexión
     */
    public boolean checkConnection() {
        if (!connected) {
            return false;
        }

        if (channel == null || !channel.isConnected()) {
            this.connected = false;
            return false;
        }

        return true;
    }
}