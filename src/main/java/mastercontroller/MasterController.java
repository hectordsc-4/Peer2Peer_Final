package mastercontroller;

import model.Model;
import controller.Controller;
import view.View;
import coms.Coms;
import channel.Channel;
import channel.HealthChannel;
import connectors.ServerConnector;
import connectors.ClientConnector;
import utils.NetworkUtils;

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

    // Timer para health checks
    private Timer healthCheckTimer;
    private static final long HEALTH_CHECK_INTERVAL = 3000;

    public MasterController() {
        System.out.println("\n🎮🎮🎮 MASTERCONTROLLER: CONSTRUCTOR");
        initializeCommunications();
    }

    private void initializeCommunications() {
        System.out.println("📡 MasterController: Inicializando comunicaciones");

        this.coms = new Coms(this);
        this.channel = new Channel(this);
        this.healthChannel = new HealthChannel(this);
        this.serverConnector = new ServerConnector(this);
        this.clientConnector = new ClientConnector(this);

        // Establecer referencias cruzadas
        channel.setComs(coms);
        channel.setHealthChannel(healthChannel);
        coms.setChannel(channel);

        serverConnector.setChannel(channel);
        serverConnector.setHealthChannel(healthChannel);
        clientConnector.setChannel(channel);
        clientConnector.setHealthChannel(healthChannel);

        System.out.println("✅ MasterController: Comunicaciones listas");
    }

    /**
     * Inicia la aplicación completa
     */
    public void startApplication(boolean asServer) {
        System.out.println("\n🎮🎮🎮 MASTERCONTROLLER: INICIANDO APLICACIÓN");

        this.isServer = asServer;

        // Crear MVC
        this.model = new Model();
        this.view = new View(model);
        this.controller = new Controller(model, view);

        // Conectar Controller con MasterController
        this.controller.setMasterController(this);

        // Configurar rol en modelo
        model.setServer(asServer);

        // Iniciar la aplicación en Controller
        this.controller.startApplication(asServer);

        System.out.println("✅ MasterController: Aplicación iniciada");
        System.out.println("   📍 IP Local: " + NetworkUtils.getLocalIP());
    }

    // ==================== RECEPCIÓN DE ACCIONES DEL CONTROLLER ====================

    /**
     * Recibe acciones del Controller
     */
    public void handleControllerAction(String action, Object data) {
        System.out.println("\n📨 MasterController: Acción RECIBIDA del Controller -> " + action);

        switch (action) {
            case "START_SERVER":
                if (data instanceof Controller.ConnectionInfo) {
                    Controller.ConnectionInfo info = (Controller.ConnectionInfo) data;
                    System.out.println("   → Iniciando SERVIDOR en puerto " + info.port);
                    startServer(info.port);
                }
                break;

            case "CONNECT_TO_SERVER":
                if (data instanceof Controller.ConnectionInfo) {
                    Controller.ConnectionInfo info = (Controller.ConnectionInfo) data;
                    System.out.println("   → Conectando a SERVIDOR " + info.host + ":" + info.port);
                    connectToServer(info.host, info.port);
                }
                break;

            case "DISCONNECT":
                handleDisconnect();
                break;

            // ===== CASOS CRÍTICOS PARA TRANSFERENCIA DE PELOTAS =====
            case "BALL_TO_CLIENT":
                if (data instanceof Model.Ball) {
                    Model.Ball ball = (Model.Ball) data;
                    System.out.println("   🔴🔴🔴 Enviando pelota al CLIENTE: " + ball);
                    sendBallToPeer(ball);
                }
                break;

            case "BALL_TO_SERVER":
                if (data instanceof Model.Ball) {
                    Model.Ball ball = (Model.Ball) data;
                    System.out.println("   🔵🔵🔵 Enviando pelota al SERVIDOR: " + ball);
                    sendBallToPeer(ball);
                }
                break;

            case "CONNECTION_FAILED":
                handleConnectionFailed();
                break;

            case "APPLICATION_STOPPED":
                handleApplicationStopped();
                break;

            case "BALL_GENERATED":
            case "BALL_REMOVED":
                // Solo logging, no acción de red necesaria
                break;

            default:
                System.out.println("   → Acción desconocida: " + action);
        }
    }

    // ==================== MÉTODOS DE CONEXIÓN ====================

    /**
     * Inicia el servidor para aceptar conexiones entrantes
     */
    private void startServer(int port) {
        System.out.println("🌐 MasterController: Iniciando servidor en puerto " + port);
        this.peerPort = port;

        if (serverConnector != null) {
            serverConnector.startServer(port);

            System.out.println("\n🔴🔴🔴 SERVIDOR LISTO 🔴🔴🔴");
            System.out.println("   IP Local: " + NetworkUtils.getLocalIP());
            System.out.println("   Puerto: " + port);
            System.out.println("   Esperando conexión de cliente...\n");

            if (view != null) {
                view.showMessage("Servidor listo en puerto " + port);
                view.showConnectionStatus(false);
            }
        }
    }

    /**
     * Conecta como cliente a un servidor remoto
     */
    private void connectToServer(String host, int port) {
        System.out.println("🌐 MasterController: Conectando a servidor " + host + ":" + port);
        this.peerHost = host;
        this.peerPort = port;

        if (clientConnector != null) {
            clientConnector.connect(host, port);

            if (view != null) {
                view.showMessage("Conectando a " + host + ":" + port + "...");
            }
        }
    }

    private void handleDisconnect() {
        System.out.println("🔌 MasterController: Desconectando");
        this.isConnected = false;

        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
            healthCheckTimer = null;
        }

        if (channel != null) {
            channel.close();
        }

        if (model != null) {
            model.setConnected(false);
            model.setPeerAlive(false);
        }
    }

    private void handleConnectionFailed() {
        System.out.println("❌ MasterController: Conexión fallida");
        this.isConnected = false;

        if (model != null) {
            model.setConnected(false);
            model.setPeerAlive(false);
        }
    }

    private void handleApplicationStopped() {
        System.out.println("🛑 MasterController: Aplicación deteniéndose");

        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
        }

        if (channel != null) {
            channel.close();
        }

        if (view != null) {
            view.close();
        }
    }

    // ==================== MÉTODO CRÍTICO: ENVÍO DE PELOTAS AL PEER ====================

    /**
     * Envía una pelota al otro dispositivo
     */
    private void sendBallToPeer(Model.Ball ball) {
        // VERIFICACIÓN 1: ¿Hay conexión?
        if (!isConnected) {
            System.out.println("⚠️ MasterController: No se puede enviar pelota - NO CONECTADO");
            System.out.println("   La pelota se pierde: " + ball);
            return;
        }

        // VERIFICACIÓN 2: ¿La pelota es válida?
        if (ball == null) {
            System.out.println("⚠️ MasterController: Pelota nula, no se envía");
            return;
        }

        System.out.println("\n📤 MasterController: ENVIANDO PELOTA AL PEER");
        System.out.println("   Pelota: " + ball);
        System.out.println("   Destino: " + peerHost + ":" + peerPort);
        System.out.println("   Rol local: " + (isServer ? "SERVIDOR" : "CLIENTE"));

        // Crear mensaje con cabecera 0 (bola)
        // Formato: [cabecera(1)][x(4)][y(4)][speedX(4)][speedY(4)][size(4)] = 25 bytes
        byte[] ballData = new byte[25];
        ballData[0] = 0; // Cabecera: 0 para bola

        // Empaquetar datos de la pelota
        intToBytes(ball.getX(), ballData, 1);
        intToBytes(ball.getY(), ballData, 5);
        intToBytes(ball.getSpeedX(), ballData, 9);
        intToBytes(ball.getSpeedY(), ballData, 13);
        intToBytes(ball.getSize(), ballData, 17);

        // VERIFICACIÓN 3: ¿Coms existe?
        if (coms == null) {
            System.err.println("❌ MasterController: Coms es NULL");
            return;
        }

        // Enviar a través de Coms
        boolean enviado = coms.sendMessage(ballData);

        if (enviado) {
            System.out.println("   ✅✅✅ Mensaje ENVIADO correctamente: " + ballData.length + " bytes");
            System.out.println("   📊 Datos: x=" + ball.getX() + ", y=" + ball.getY() +
                    ", vx=" + ball.getSpeedX() + ", vy=" + ball.getSpeedY() +
                    ", size=" + ball.getSize());
        } else {
            System.err.println("   ❌❌❌ Error al ENVIAR mensaje");
        }
    }

    // ==================== RECEPCIÓN DE EVENTOS DE COMUNICACIONES ====================

    /**
     * Callback cuando el servidor se inicia
     */
    public void onServerStarted(boolean success, String message) {
        if (success) {
            System.out.println("✅ MasterController: Servidor iniciado correctamente");
        } else {
            System.err.println("❌ MasterController: Error al iniciar servidor: " + message);
            if (view != null) {
                view.showConnectionError("Error al iniciar servidor: " + message);
            }
        }
    }

    /**
     * Callback cuando el cliente se conecta (tanto en servidor como en cliente)
     */
    public void onClientConnected(boolean success, String message) {
        if (success) {
            System.out.println("\n✅✅✅ MasterController: CONEXIÓN ESTABLECIDA ✅✅✅");
            this.isConnected = true;

            if (model != null) {
                model.setConnected(true);
                model.setPeerAlive(true);
            }

            if (view != null) {
                view.showConnectionStatus(true);
                view.showMessage("Conectado a " + peerHost + ":" + peerPort);
            }

            // Iniciar health checks
            startHealthCheckTimer();

        } else {
            System.err.println("❌ MasterController: Error de conexión: " + message);
            if (view != null) {
                view.showConnectionError("Error al conectar: " + message);
            }
        }
    }

    /**
     * MÉTODO CRÍTICO: Callback cuando se recibe un mensaje
     */
    public void onMessageReceived(byte[] data) {
        if (data == null || data.length == 0) {
            System.out.println("⚠️ MasterController: Mensaje vacío recibido");
            return;
        }

        int header = data[0];
        System.out.println("\n📩 MasterController: MENSAJE RECIBIDO - Cabecera: " + header);

        switch (header) {
            case 0: // Bola recibida
                System.out.println("   🏀 Tipo: PELOTA");
                handleBallReceived(data);
                break;

            case 1: // Pregunta de health check
                System.out.println("   ❤️ Tipo: HEALTH CHECK QUESTION");
                handleHealthCheckQuestion(data);
                break;

            case 2: // Respuesta de health check
                System.out.println("   ❤️ Tipo: HEALTH CHECK RESPONSE");
                handleHealthCheckResponse(data);
                break;

            default:
                System.out.println("   ❓ Tipo DESCONOCIDO: " + header);
        }
    }

    /**
     * Procesa una pelota recibida del otro dispositivo
     */
    private void handleBallReceived(byte[] data) {
        if (data.length < 25) {
            System.err.println("❌ MasterController: Datos de pelota incompletos");
            return;
        }

        // Desempaquetar datos
        int x = bytesToInt(data, 1);
        int y = bytesToInt(data, 5);
        int speedX = bytesToInt(data, 9);
        int speedY = bytesToInt(data, 13);
        int size = bytesToInt(data, 17);

        System.out.println("   📦 Pelota recibida: (" + x + "," + y +
                ") vel=(" + speedX + "," + speedY + ") size=" + size);

        // Crear pelota
        Model.Ball ball = new Model.Ball(x, y, speedX, speedY, size);

        // VERIFICACIÓN: ¿Controller existe?
        if (controller == null) {
            System.err.println("❌ MasterController: Controller es NULL, no se puede entregar pelota");
            return;
        }

        // Entregar al Controller del receptor
        System.out.println("   → Entregando pelota al Controller");
        controller.receiveBallFromPeer(ball);
        System.out.println("   ✅ Pelota entregada al Controller");
    }

    private void handleHealthCheckQuestion(byte[] data) {
        System.out.println("❤️ MasterController: Respondiendo a health check");

        // Enviar respuesta (cabecera 2)
        byte[] response = new byte[1];
        response[0] = 2; // Respuesta

        if (coms != null) {
            coms.sendMessage(response);
        }

        if (healthChannel != null) {
            healthChannel.receiveHealthCheck();
        }
    }

    private void handleHealthCheckResponse(byte[] data) {
        System.out.println("❤️ MasterController: Health check response recibido");

        if (healthChannel != null) {
            healthChannel.receiveHealthCheck();
        }

        if (controller != null) {
            controller.receiveHealthCheckResponse();
        }

        if (model != null) {
            model.setPeerAlive(true);
        }
    }

    /**
     * Callback cuando se pierde la conexión
     */
    public void onConnectionLost() {
        System.out.println("⚠️ MasterController: CONEXIÓN PERDIDA");
        this.isConnected = false;

        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
            healthCheckTimer = null;
        }

        if (model != null) {
            model.setConnected(false);
            model.setPeerAlive(false);
            model.resetHealthCheck();
        }

        if (view != null) {
            view.showConnectionError("Conexión perdida");
            view.showConnectionStatus(false);
        }
    }

    /**
     * Callback cuando hay timeout de health check
     */
    public void onHealthCheckTimeout() {
        System.out.println("⚠️ MasterController: HEALTH CHECK TIMEOUT");

        if (isConnected) {
            System.out.println("🔄 MasterController: Reiniciando conexión");

            if (channel != null) {
                channel.close();
            }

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

    // ==================== HEALTH CHECKS ====================

    private void startHealthCheckTimer() {
        if (healthCheckTimer != null) {
            healthCheckTimer.cancel();
        }

        healthCheckTimer = new Timer();
        healthCheckTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                if (isConnected && healthChannel != null) {
                    healthChannel.sendHealthCheck();
                }
            }
        }, HEALTH_CHECK_INTERVAL, HEALTH_CHECK_INTERVAL);

        System.out.println("❤️ MasterController: HealthCheck timer iniciado");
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

    public Model getModel() { return model; }
    public Controller getController() { return controller; }
    public View getView() { return view; }
    public Coms getComs() { return coms; }
    public Channel getChannel() { return channel; }
    public HealthChannel getHealthChannel() { return healthChannel; }
    public boolean isConnected() { return isConnected; }
    public boolean isServer() { return isServer; }
}