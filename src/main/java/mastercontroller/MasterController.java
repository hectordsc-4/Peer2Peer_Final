package mastercontroller;

import model.Model;
import controller.Controller;
import view.View;
import coms.Coms;
import channel.Channel;
import channel.HealthChannel;
import connectors.ServerConnector;
import connectors.ClientConnector;

import java.util.Timer;
import java.util.TimerTask;

public class MasterController {

    // Referencias al MVC
    private Model model;
    private Controller controller;
    private View view;

    // Referencias al sistema de comunicaciones
    private Coms coms;
    private Channel channel;
    private HealthChannel healthChannel;
    private ServerConnector serverConnector;
    private ClientConnector clientConnector;

    // Estado del MasterController
    private boolean isServer;
    private boolean isConnected;
    private String peerHost;
    private int peerPort;

    // Timer para health checks periódicos
    private Timer healthCheckTimer;
    private static final long HEALTH_CHECK_INTERVAL = 3000; // 3 segundos

    public MasterController() {
        System.out.println("\n🎮🎮🎮 MASTERCONTROLLER: CONSTRUCTOR 🎮🎮🎮");
        // Inicializar el sistema de comunicaciones
        initializeCommunications();
    }

    private void initializeCommunications() {
        System.out.println("📡 MasterController: Inicializando sistema de comunicaciones");

        // Crear instancias de las clases de comunicación
        this.coms = new Coms(this);
        this.channel = new Channel(this);
        this.healthChannel = new HealthChannel(this);
        this.serverConnector = new ServerConnector(this);
        this.clientConnector = new ClientConnector(this);

        // Establecer referencias cruzadas
        channel.setComs(coms);
        channel.setHealthChannel(healthChannel);
        coms.setChannel(channel);

        // Configurar referencias en connectors
        serverConnector.setChannel(channel);
        serverConnector.setHealthChannel(healthChannel);
        clientConnector.setChannel(channel);
        clientConnector.setHealthChannel(healthChannel);

        System.out.println("✅ MasterController: Comunicaciones inicializadas");
        System.out.println("   • Coms: " + (coms != null ? "OK" : "NULL"));
        System.out.println("   • Channel: " + (channel != null ? "OK" : "NULL"));
        System.out.println("   • HealthChannel: " + (healthChannel != null ? "OK" : "NULL"));
        System.out.println("   • ServerConnector: " + (serverConnector != null ? "OK" : "NULL"));
        System.out.println("   • ClientConnector: " + (clientConnector != null ? "OK" : "NULL"));
    }

    /**
     * MÉTODO CRÍTICO: Inicia la aplicación completa
     * Este método es llamado desde Main
     */
    public void startApplication(boolean asServer) {
        System.out.println("\n🎮🎮🎮 MASTERCONTROLLER: INICIANDO APLICACIÓN en modo " +
                (asServer ? "SERVIDOR" : "CLIENTE") + " 🎮🎮🎮");

        this.isServer = asServer;

        // PASO 1: Crear el MODELO
        System.out.println("\n📦 MasterController: Creando Modelo");
        this.model = new Model();

        // PASO 2: Crear la VISTA
        System.out.println("🖥️ MasterController: Creando Vista");
        this.view = new View(model);

        // PASO 3: Crear el CONTROLADOR
        System.out.println("🎮 MasterController: Creando Controlador");
        this.controller = new Controller(model, view);

        // PASO 4: ¡CONECTAR CONTROLLER CON MASTERCONTROLLER!
        System.out.println("🔗 MasterController: Conectando Controller con MasterController");
        this.controller.setMasterController(this);

        // PASO 5: Configurar el modelo con el rol
        System.out.println("⚙️ MasterController: Configurando rol en modelo");
        model.setServer(asServer);

        // PASO 6: ¡INICIAR LA APLICACIÓN EN EL CONTROLLER!
        System.out.println("🚀 MasterController: Llamando a controller.startApplication()");
        this.controller.startApplication(asServer);

        // PASO 7: Verificar que todo está conectado
        verifyConnections();

        System.out.println("\n✅✅✅ MASTERCONTROLLER: APLICACIÓN INICIADA CORRECTAMENTE ✅✅✅");
    }

    /**
     * Verifica que todas las conexiones estén establecidas
     */
    private void verifyConnections() {
        System.out.println("\n🔍 MasterController: Verificando conexiones:");
        System.out.println("   • Model: " + (model != null ? "✓" : "✗"));
        System.out.println("   • View: " + (view != null ? "✓" : "✗"));
        System.out.println("   • Controller: " + (controller != null ? "✓" : "✗"));
        System.out.println("   • Controller -> MasterController: " +
                (controller.getMasterController() != null ? "✓" : "✗"));
    }

    private void startHealthCheckTimer() {
        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
        }

        healthCheckTimer = new Timer();
        healthCheckTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                if (isConnected) {
                    performHealthCheck();
                }
            }
        }, HEALTH_CHECK_INTERVAL, HEALTH_CHECK_INTERVAL);

        System.out.println("❤️ MasterController: HealthCheck timer iniciado");
    }

    private void performHealthCheck() {
        // El HealthChannel envía un mensaje de tipo 1 (pregunta)
        if (healthChannel != null) {
            healthChannel.sendHealthCheck();
        }
    }

    // ==================== MÉTODOS PARA RECIBIR NOTIFICACIONES DEL CONTROLLER ====================

    /**
     * MÉTODO CRÍTICO: Recibe acciones del Controller
     * Este método es llamado desde Controller.notifyMasterController()
     */
    public void handleControllerAction(String action, Object data) {
        System.out.println("📨 MasterController: Acción RECIBIDA del Controller -> " + action);

        switch (action) {
            case "APPLICATION_STOPPED":
                handleApplicationStopped();
                break;

            case "BALL_GENERATED":
                System.out.println("   → Pelota generada localmente");
                break;

            case "BALL_REMOVED":
                System.out.println("   → Pelota eliminada localmente");
                break;

            case "BALLS_REMOVED_ALL":
                System.out.println("   → Todas las pelotas eliminadas");
                break;

            case "START_SERVER":
                if (data instanceof Controller.ConnectionInfo) {
                    Controller.ConnectionInfo info = (Controller.ConnectionInfo) data;
                    System.out.println("   → Iniciando servidor en puerto " + info.port);
                    startServer(info.port);
                }
                break;

            case "CONNECT_TO_SERVER":
                if (data instanceof Controller.ConnectionInfo) {
                    Controller.ConnectionInfo info = (Controller.ConnectionInfo) data;
                    System.out.println("   → Conectando a servidor " + info.host + ":" + info.port);
                    connectToServer(info.host, info.port);
                }
                break;

            case "DISCONNECT":
                System.out.println("   → Desconectando del peer");
                handleDisconnect();
                break;

            case "BALL_TO_CLIENT":
                // Una pelota ha pasado del servidor al cliente
                if (data instanceof Model.Ball) {
                    System.out.println("   → Enviando pelota al CLIENTE");
                    sendBallToPeer((Model.Ball) data);
                }
                break;

            case "BALL_TO_SERVER":
                // Una pelota ha pasado del cliente al servidor
                if (data instanceof Model.Ball) {
                    System.out.println("   → Enviando pelota al SERVIDOR");
                    sendBallToPeer((Model.Ball) data);
                }
                break;

            case "CONNECTION_FAILED":
                System.out.println("   → Conexión fallida");
                handleConnectionFailed();
                break;

            case "HEALTH_CHECK_REQUEST":
                System.out.println("   → Solicitando health check");
                if (healthChannel != null) {
                    healthChannel.sendHealthCheck();
                }
                break;

            default:
                System.out.println("   → Acción desconocida: " + action);
        }
    }

    // ==================== MÉTODOS DE CONEXIÓN ====================

    private void startServer(int port) {
        System.out.println("🌐 MasterController: Iniciando servidor en puerto " + port);
        this.peerPort = port;

        // Usar ServerConnector para establecer el servidor
        if (serverConnector != null) {
            serverConnector.startServer(port);
        } else {
            System.err.println("❌ MasterController: ServerConnector es null");
        }
    }

    private void connectToServer(String host, int port) {
        System.out.println("🌐 MasterController: Conectando a servidor " + host + ":" + port);
        this.peerHost = host;
        this.peerPort = port;

        // Usar ClientConnector para conectar al servidor
        if (clientConnector != null) {
            clientConnector.connect(host, port);

            // Iniciar health checks cuando conecte
            startHealthCheckTimer();
        } else {
            System.err.println("❌ MasterController: ClientConnector es null");
        }
    }

    private void handleDisconnect() {
        System.out.println("🔌 MasterController: Desconectando");
        this.isConnected = false;

        // Detener health checks
        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
            healthCheckTimer = null;
        }

        // Cerrar conexiones
        if (channel != null) {
            channel.close();
        }

        // Actualizar modelo
        if (model != null) {
            model.setConnected(false);
            model.setPeerAlive(false);
        }
    }

    private void handleConnectionFailed() {
        System.out.println("❌ MasterController: Conexión fallida");
        this.isConnected = false;

        // Actualizar modelo
        if (model != null) {
            model.setConnected(false);
            model.setPeerAlive(false);
        }
    }

    private void handleApplicationStopped() {
        System.out.println("🛑 MasterController: Aplicación deteniéndose");

        // Detener timer
        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
            healthCheckTimer = null;
        }

        // Cerrar conexiones
        if (channel != null) {
            channel.close();
        }

        // Cerrar vista
        if (view != null) {
            view.close();
        }
    }

    // ==================== MÉTODOS PARA ENVÍO DE DATOS ====================

    private void sendBallToPeer(Model.Ball ball) {
        if (!isConnected) {
            System.out.println("⚠️ MasterController: No se puede enviar pelota - no conectado");
            return;
        }

        if (ball == null) {
            System.out.println("⚠️ MasterController: Pelota nula, no se envía");
            return;
        }

        System.out.println("📤 MasterController: Enviando pelota al peer: " + ball.toString());

        // Crear mensaje con cabecera 0 (bola)
        // Formato: [cabecera(1 byte)][x(4 bytes)][y(4 bytes)][speedX(4 bytes)][speedY(4 bytes)][size(4 bytes)]
        byte[] ballData = new byte[25]; // 1 + 6*4 = 25 bytes
        ballData[0] = 0; // Cabecera: 0 para bola

        // Empaquetar datos de la pelota
        intToBytes(ball.getX(), ballData, 1);
        intToBytes(ball.getY(), ballData, 5);
        intToBytes(ball.getSpeedX(), ballData, 9);
        intToBytes(ball.getSpeedY(), ballData, 13);
        intToBytes(ball.getSize(), ballData, 17);

        // Enviar a través de Coms
        if (coms != null) {
            coms.sendMessage(ballData);
            System.out.println("   ✅ Mensaje enviado: " + ballData.length + " bytes");
        } else {
            System.err.println("❌ MasterController: Coms es null");
        }
    }

    // ==================== MÉTODOS PARA RECIBIR NOTIFICACIONES DE COMUNICACIONES ====================

    public void onServerStarted(boolean success, String message) {
        if (success) {
            System.out.println("✅ MasterController: Servidor iniciado correctamente");
            this.isConnected = true;
            if (model != null) {
                model.setConnected(true);
            }
        } else {
            System.err.println("❌ MasterController: Error al iniciar servidor: " + message);
            if (view != null) {
                view.showConnectionError("Error al iniciar servidor: " + message);
            }
        }
    }

    public void onClientConnected(boolean success, String message) {
        if (success) {
            System.out.println("✅ MasterController: Cliente conectado correctamente");
            this.isConnected = true;
            if (model != null) {
                model.setConnected(true);
                model.setPeerAlive(true);
            }
        } else {
            System.err.println("❌ MasterController: Error al conectar cliente: " + message);
            if (view != null) {
                view.showConnectionError("Error al conectar: " + message);
            }
        }
    }

    public void onMessageReceived(byte[] data) {
        if (data == null || data.length == 0) {
            System.out.println("⚠️ MasterController: Mensaje recibido vacío");
            return;
        }

        int header = data[0];
        System.out.println("📩 MasterController: Mensaje RECIBIDO - Cabecera: " + header);

        switch (header) {
            case 0: // Bola recibida
                handleBallReceived(data);
                break;

            case 1: // Pregunta de health check
                System.out.println("   → Health check QUESTION recibido");
                handleHealthCheckQuestion(data);
                break;

            case 2: // Respuesta de health check
                System.out.println("   → Health check RESPONSE recibido");
                handleHealthCheckResponse(data);
                break;

            default:
                System.out.println("   → Cabecera desconocida: " + header);
        }
    }

    private void handleBallReceived(byte[] data) {
        if (data.length < 25) {
            System.err.println("❌ MasterController: Datos de pelota incompletos");
            return;
        }

        // Desempaquetar datos de la pelota
        int x = bytesToInt(data, 1);
        int y = bytesToInt(data, 5);
        int speedX = bytesToInt(data, 9);
        int speedY = bytesToInt(data, 13);
        int size = bytesToInt(data, 17);

        System.out.println("   → Pelota recibida: (" + x + "," + y + ") vel=(" + speedX + "," + speedY + ") size=" + size);

        // Crear pelota
        Model.Ball ball = new Model.Ball(x, y, speedX, speedY, size);

        // Notificar al controller
        if (controller != null) {
            controller.receiveBallFromPeer(ball);
            System.out.println("   ✅ Pelota entregada al Controller");
        } else {
            System.err.println("❌ MasterController: Controller es null");
        }
    }

    private void handleHealthCheckQuestion(byte[] data) {
        System.out.println("❤️ MasterController: Respondiendo a health check");

        // Enviar respuesta (cabecera 2)
        byte[] response = new byte[1];
        response[0] = 2; // Respuesta

        if (coms != null) {
            coms.sendMessage(response);
        }

        // Actualizar health channel
        if (healthChannel != null) {
            healthChannel.receiveHealthCheck();
        }
    }

    private void handleHealthCheckResponse(byte[] data) {
        System.out.println("❤️ MasterController: Health check response procesado");

        // Notificar al health channel
        if (healthChannel != null) {
            healthChannel.receiveHealthCheck();
        }

        // Notificar al controller
        if (controller != null) {
            controller.receiveHealthCheckResponse();
        }

        // Actualizar modelo
        if (model != null) {
            model.setPeerAlive(true);
        }
    }

    public void onConnectionLost() {
        System.out.println("⚠️ MasterController: CONEXIÓN PERDIDA");
        this.isConnected = false;

        // Actualizar modelo
        if (model != null) {
            model.setConnected(false);
            model.setPeerAlive(false);
            model.resetHealthCheck();
        }

        // Detener health checks
        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
            healthCheckTimer = null;
        }

        // Notificar a la vista
        if (view != null) {
            view.showConnectionError("Conexión perdida");
        }
    }

    public void onHealthCheckTimeout() {
        System.out.println("⚠️ MasterController: HEALTH CHECK TIMEOUT");

        // El HealthChannel detectó timeout, hay que reiniciar la conexión
        if (isConnected) {
            System.out.println("🔄 MasterController: Reiniciando conexión por timeout");

            // Cerrar canal actual
            if (channel != null) {
                channel.close();
            }

            // Intentar reconectar según el rol
            if (isServer) {
                if (serverConnector != null) {
                    serverConnector.restartServer();
                }
            } else {
                if (clientConnector != null) {
                    clientConnector.reconnect();
                }
            }
        }
    }

    // ==================== MÉTODOS UTILITARIOS ====================

    private void intToBytes(int value, byte[] bytes, int offset) {
        bytes[offset] = (byte) (value & 0xFF);
        bytes[offset + 1] = (byte) ((value >> 8) & 0xFF);
        bytes[offset + 2] = (byte) ((value >> 16) & 0xFF);
        bytes[offset + 3] = (byte) ((value >> 24) & 0xFF);
    }

    private int bytesToInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) |
                ((bytes[offset + 1] & 0xFF) << 8) |
                ((bytes[offset + 2] & 0xFF) << 16) |
                ((bytes[offset + 3] & 0xFF) << 24);
    }

    // ==================== GETTERS ====================

    public boolean isServer() {
        return isServer;
    }

    public boolean isConnected() {
        return isConnected;
    }

    public String getPeerHost() {
        return peerHost;
    }

    public int getPeerPort() {
        return peerPort;
    }

    public Model getModel() {
        return model;
    }

    public Controller getController() {
        return controller;
    }

    public View getView() {
        return view;
    }

    public Coms getComs() {
        return coms;
    }

    public Channel getChannel() {
        return channel;
    }

    public HealthChannel getHealthChannel() {
        return healthChannel;
    }

    public ServerConnector getServerConnector() {
        return serverConnector;
    }

    public ClientConnector getClientConnector() {
        return clientConnector;
    }
}