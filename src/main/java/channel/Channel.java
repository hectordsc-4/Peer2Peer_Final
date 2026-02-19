package channel;

import mastercontroller.MasterController;
import coms.Coms;
import channel.HealthChannel;

import java.net.*;
import java.io.*;

public class Channel {

    private MasterController masterController;
    private Coms coms;
    private HealthChannel healthChannel;

    // Socket y streams de comunicación
    private Socket socket;
    private DataInputStream inputStream;
    private DataOutputStream outputStream;

    // Estado del canal
    private boolean connected;
    private String remoteHost;
    private int remotePort;

    // Lock para operaciones concurrentes
    private final Object sendLock = new Object();
    private final Object receiveLock = new Object();

    // Buffer para recepción de mensajes
    private static final int BUFFER_SIZE = 4096;
    private byte[] receiveBuffer;

    // Timeouts
    private static final int CONNECTION_TIMEOUT = 5000; // 5 segundos
    private static final int SO_TIMEOUT = 100; // 100 ms para no bloquear

    public Channel(MasterController masterController) {
        this.masterController = masterController;
        this.connected = false;
        this.receiveBuffer = new byte[BUFFER_SIZE];

        System.out.println("📡 Channel: CREADO");
    }

    // Métodos para establecer referencias
    public void setComs(Coms coms) {
        this.coms = coms;
        System.out.println("📡 Channel: Coms CONECTADO");
    }

    public void setHealthChannel(HealthChannel healthChannel) {
        this.healthChannel = healthChannel;
        System.out.println("📡 Channel: HealthChannel CONECTADO");
    }

    // ==================== MÉTODOS DE CONEXIÓN ====================

    /**
     * Establece conexión como cliente
     */
    public boolean connectAsClient(String host, int port) {
        System.out.println("\n📡 Channel: Intentando CONECTAR como cliente a " + host + ":" + port);

        synchronized (this) {
            try {
                // Crear socket y conectar con timeout
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), CONNECTION_TIMEOUT);

                // Configurar timeouts
                socket.setSoTimeout(SO_TIMEOUT);
                socket.setTcpNoDelay(true); // Deshabilitar Nagle para menor latencia

                // Obtener streams
                inputStream = new DataInputStream(socket.getInputStream());
                outputStream = new DataOutputStream(socket.getOutputStream());

                this.remoteHost = host;
                this.remotePort = port;
                this.connected = true;

                System.out.println("📡✅ Channel: CONECTADO a " + host + ":" + port);
                System.out.println("   Socket local: " + socket.getLocalSocketAddress());
                System.out.println("   Socket remoto: " + socket.getRemoteSocketAddress());

                // Notificar a Coms
                if (coms != null) {
                    coms.onConnectionEstablished();
                }

                return true;

            } catch (SocketTimeoutException e) {
                System.err.println("📡❌ Channel: TIMEOUT conectando a " + host + ":" + port);
                close();
                return false;
            } catch (IOException e) {
                System.err.println("📡❌ Channel: ERROR conectando a " + host + ":" + port + " - " + e.getMessage());
                close();
                return false;
            }
        }
    }

    /**
     * Establece conexión como servidor (aceptando conexión entrante)
     */
    public boolean acceptConnection(ServerSocket serverSocket) {
        System.out.println("\n📡 Channel: Esperando CONEXIÓN ENTRANTE...");

        synchronized (this) {
            try {
                // Aceptar conexión
                socket = serverSocket.accept();

                // Configurar timeouts
                socket.setSoTimeout(SO_TIMEOUT);
                socket.setTcpNoDelay(true);

                // Obtener streams
                inputStream = new DataInputStream(socket.getInputStream());
                outputStream = new DataOutputStream(socket.getOutputStream());

                this.remoteHost = socket.getInetAddress().getHostAddress();
                this.remotePort = socket.getPort();
                this.connected = true;

                System.out.println("📡✅ Channel: CONEXIÓN ACEPTADA de " + remoteHost + ":" + remotePort);
                System.out.println("   Socket local: " + socket.getLocalSocketAddress());

                // Notificar a Coms
                if (coms != null) {
                    coms.onConnectionEstablished();
                }

                return true;

            } catch (IOException e) {
                System.err.println("📡❌ Channel: Error aceptando conexión: " + e.getMessage());
                close();
                return false;
            }
        }
    }

    /**
     * Cierra la conexión
     */
    public void close() {
        synchronized (this) {
            System.out.println("📡 Channel: Cerrando conexión...");

            connected = false;

            // Cerrar streams
            if (inputStream != null) {
                try {
                    inputStream.close();
                    System.out.println("   InputStream cerrado");
                } catch (IOException e) { }
                inputStream = null;
            }

            if (outputStream != null) {
                try {
                    outputStream.close();
                    System.out.println("   OutputStream cerrado");
                } catch (IOException e) { }
                outputStream = null;
            }

            // Cerrar socket
            if (socket != null && !socket.isClosed()) {
                try {
                    socket.close();
                    System.out.println("   Socket cerrado");
                } catch (IOException e) { }
                socket = null;
            }

            System.out.println("📡 Channel: Conexión CERRADA");

            // Notificar a Coms
            if (coms != null) {
                coms.onConnectionLost();
            }
        }
    }

    // ==================== MÉTODOS DE ENVÍO/RECEPCIÓN ====================

    /**
     * Envía un mensaje a través del socket
     */
    public boolean sendMessage(byte[] message) {
        if (!isConnected()) {
            System.err.println("📡 Channel: No se puede enviar mensaje - canal NO CONECTADO");
            return false;
        }

        synchronized (sendLock) {
            try {
                if (message == null || message.length == 0) {
                    System.err.println("📡 Channel: Mensaje VACÍO");
                    return false;
                }

                // Formato: [longitud(4 bytes)][datos]
                outputStream.writeInt(message.length);
                outputStream.write(message);
                outputStream.flush();

                System.out.println("📡 Channel: Mensaje ENVIADO - " + message.length + " bytes");

                // Registrar en HealthChannel si es un mensaje de health check
                if (healthChannel != null && message.length > 0) {
                    byte header = message[0];
                    if (header == 1) { // Pregunta de health check
                        healthChannel.onHealthCheckSent();
                    }
                }

                return true;

            } catch (IOException e) {
                System.err.println("📡❌ Channel: Error ENVIANDO mensaje: " + e.getMessage());

                // Si hay error, la conexión probablemente está rota
                if (connected) {
                    close();
                }

                return false;
            }
        }
    }

    /**
     * Recibe un mensaje del socket (non-blocking)
     */
    public byte[] receiveMessage() {
        if (!isConnected()) {
            return null;
        }

        synchronized (receiveLock) {
            try {
                // Verificar si hay datos disponibles
                if (inputStream.available() == 0) {
                    return null;
                }

                // Leer longitud del mensaje
                int length;
                try {
                    length = inputStream.readInt();
                } catch (EOFException e) {
                    // Conexión cerrada por el peer
                    System.out.println("📡 Channel: Peer cerró la conexión (EOF)");
                    close();
                    return null;
                }

                // Validar longitud
                if (length <= 0 || length > BUFFER_SIZE) {
                    System.err.println("📡 Channel: Longitud de mensaje INVÁLIDA: " + length);
                    return null;
                }

                // Leer datos
                byte[] message = new byte[length];
                int bytesRead = 0;
                int remaining = length;

                while (remaining > 0) {
                    int read = inputStream.read(message, bytesRead, remaining);
                    if (read == -1) {
                        // Fin de stream inesperado
                        System.out.println("📡 Channel: Fin de stream INESPERADO");
                        close();
                        return null;
                    }
                    bytesRead += read;
                    remaining -= read;
                }

                System.out.println("📡 Channel: Mensaje RECIBIDO - " + length + " bytes");

                // Registrar en HealthChannel si es un mensaje de health check
                if (healthChannel != null && message.length > 0) {
                    byte header = message[0];
                    if (header == 1 || header == 2) { // Pregunta o respuesta
                        healthChannel.onHealthCheckReceived(header);
                    }
                }

                return message;

            } catch (SocketTimeoutException e) {
                // Timeout normal, no hay datos disponibles
                return null;

            } catch (IOException e) {
                System.err.println("📡❌ Channel: Error RECIBIENDO mensaje: " + e.getMessage());

                // Si hay error, la conexión probablemente está rota
                if (connected) {
                    close();
                }

                return null;
            }
        }
    }

    // ==================== MÉTODOS DE ESTADO ====================

    public boolean isConnected() {
        if (!connected) return false;
        if (socket == null || socket.isClosed() || socket.isInputShutdown() || socket.isOutputShutdown()) {
            connected = false;
            return false;
        }
        return true;
    }

    public String getRemoteHost() {
        return remoteHost;
    }

    public int getRemotePort() {
        return remotePort;
    }

    public String getConnectionInfo() {
        if (connected && socket != null && !socket.isClosed()) {
            return "Conectado a " + remoteHost + ":" + remotePort +
                    " (local: " + socket.getLocalSocketAddress() + ")";
        } else {
            return "Desconectado";
        }
    }

    // ==================== MÉTODOS DE CONFIGURACIÓN ====================

    /**
     * Configura el timeout de socket (ms)
     */
    public void setSoTimeout(int timeout) {
        if (socket != null && !socket.isClosed()) {
            try {
                socket.setSoTimeout(timeout);
                System.out.println("📡 Channel: SO_TIMEOUT configurado a " + timeout + "ms");
            } catch (SocketException e) {
                System.err.println("📡 Channel: Error configurando timeout: " + e.getMessage());
            }
        }
    }

    /**
     * Habilita/deshabilita TCP_NODELAY
     */
    public void setTcpNoDelay(boolean on) {
        if (socket != null && !socket.isClosed()) {
            try {
                socket.setTcpNoDelay(on);
                System.out.println("📡 Channel: TCP_NODELAY = " + on);
            } catch (SocketException e) {
                System.err.println("📡 Channel: Error configurando TCP_NODELAY: " + e.getMessage());
            }
        }
    }

    // ==================== MÉTODOS DE UTILIDAD ====================

    /**
     * Verifica si la conexión está activa (envía un heartbeat)
     */
    public boolean isConnectionAlive() {
        if (!isConnected()) return false;

        try {
            // Enviar un paquete de prueba (0 bytes)
            outputStream.writeInt(0);
            outputStream.flush();
            return true;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    /**
     * Obtiene estadísticas del canal
     */
    public String getStats() {
        StringBuilder stats = new StringBuilder();
        stats.append("📊 Channel Stats:\n");
        stats.append("  Conectado: ").append(connected).append("\n");
        if (connected && socket != null) {
            stats.append("  Peer: ").append(remoteHost).append(":").append(remotePort).append("\n");
            stats.append("  Local: ").append(socket.getLocalSocketAddress()).append("\n");
            stats.append("  Socket: ").append(socket.isClosed() ? "Cerrado" : "Abierto").append("\n");
            stats.append("  InputShutdown: ").append(socket.isInputShutdown()).append("\n");
            stats.append("  OutputShutdown: ").append(socket.isOutputShutdown()).append("\n");
        }
        return stats.toString();
    }
}