package controller;

import model.Model;
import view.View;
import mastercontroller.MasterController;

import java.util.Observable;
import java.util.Observer;
import java.util.Timer;
import java.util.TimerTask;
import java.util.List;
import java.util.ArrayList;

public class Controller implements Observer {

    private Model model;
    private View view;
    private Timer gameTimer;
    private static final int GAME_SPEED = 50; // 50ms = 20 FPS

    // Estados de la aplicación
    private boolean isRunning;
    private boolean isServerMode;

    // Referencia al MasterController (ahora tipada correctamente)
    private MasterController masterController;

    // Estadísticas
    private int gameLoopIterations = 0;
    private long lastDebugTime = System.currentTimeMillis();

    public Controller(Model model, View view) {
        this.model = model;
        this.view = view;
        this.isRunning = true; // CRÍTICO: Debe ser true para que el gameLoop funcione

        // Registrar el controller como observador del modelo
        model.addObserver(this);

        // Inicializar la vista
        view.setController(this);

        System.out.println("🎮 Controller: INICIALIZADO - isRunning=" + isRunning);
    }

    /**
     * NUEVO MÉTODO: Establece la referencia al MasterController
     * ¡ESTE MÉTODO ES CRÍTICO PARA LA COMUNICACIÓN!
     */
    public void setMasterController(MasterController masterController) {
        this.masterController = masterController;
        System.out.println("🎮 Controller: MasterController CONECTADO - " +
                (masterController != null ? "OK" : "NULL"));
    }

    // ==================== MÉTODOS DE INICIALIZACIÓN Y CONTROL ====================

    public void startApplication(boolean asServer) {
        this.isServerMode = asServer;
        model.setServer(asServer);

        System.out.println("🎮 Controller: INICIANDO APLICACIÓN en modo " +
                (asServer ? "SERVIDOR" : "CLIENTE"));

        // Iniciar la interfaz gráfica
        view.createAndShowGUI();

        // PEQUEÑA PAUSA PARA QUE LA GUI SE INICIALICE
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        // Iniciar el timer del juego
        startGameLoop();

        // Notificar al modelo que la aplicación ha iniciado
        model.setConnected(false);
        model.setPeerAlive(false);

        System.out.println("🎮 Controller: Aplicación iniciada correctamente");
    }

    /**
     * MÉTODO CRÍTICO: Inicia el gameLoop que mueve las pelotas
     */
    private void startGameLoop() {
        System.out.println("🔥🔥🔥 Controller: INICIANDO GAMELOOP con intervalo " + GAME_SPEED + "ms 🔥🔥🔥");

        if (gameTimer != null) {
            gameTimer.cancel();
            gameTimer = null;
        }

        gameTimer = new Timer();
        gameTimer.scheduleAtFixedRate(new TimerTask() {
            private int iteration = 0;

            @Override
            public void run() {
                iteration++;
                gameLoopIterations++;

                // Mostrar debug cada 10 iteraciones (500ms)
                if (iteration % 10 == 0) {
                    System.out.println("🔄 Controller: GAMELOOP #" + iteration +
                            " | isRunning=" + isRunning +
                            " | Pelotas=" + model.getBalls().size());
                }

                if (isRunning) {
                    try {
                        // CRÍTICO: Llamar a moveBalls() en CADA iteración
                        int ballCount = model.getBalls().size();

                        if (ballCount > 0) {
                            if (iteration % 10 == 0) {
                                System.out.println("   🏀 Moviendo " + ballCount + " pelotas...");
                            }

                            // ¡ESTA ES LA LÍNEA MÁS IMPORTANTE!
                            model.moveBalls();
                        }

                        // Verificar health check timeout
                        if (model.isHealthCheckTimeout()) {
                            handleHealthCheckTimeout();
                        }

                        // Limpiar pelotas fuera de bordes cada 20 iteraciones
                        if (iteration % 20 == 0) {
                            removeBallsOutOfBounds();
                        }

                    } catch (Exception e) {
                        System.err.println("❌ Controller: ERROR en GameLoop: " + e.getMessage());
                        e.printStackTrace();
                    }
                }
            }
        }, 0, GAME_SPEED);

        System.out.println("✅ Controller: GameLoop iniciado correctamente");
    }

    public void stopApplication() {
        System.out.println("Controller: Deteniendo aplicación...");
        isRunning = false;

        if (gameTimer != null) {
            gameTimer.cancel();
            gameTimer = null;
        }

        // Eliminar todas las pelotas
        removeAllBalls();

        // Notificar al MasterController que la aplicación se detiene
        notifyMasterController("APPLICATION_STOPPED", null);

        System.out.println("Controller: Aplicación detenida");
    }

    // ==================== MÉTODOS PARA GESTIÓN DE PELOTAS ====================

    public void generateNewBall() {
        System.out.println("\n🎯 Controller: GENERANDO NUEVA PELOTA");
        model.generateRandomBall();
        notifyMasterController("BALL_GENERATED", null);
    }

    /**
     * Método de prueba para generar una pelota con movimiento garantizado
     */
    public void generateTestBall() {
        System.out.println("\n🧪 Controller: GENERANDO PELOTA DE PRUEBA");
        Model.Ball testBall = new Model.Ball(400, 300, 5, 3, 30);
        model.addBall(testBall);
        notifyMasterController("BALL_GENERATED", null);
    }

    /**
     * Elimina una pelota específica del modelo
     */
    public void removeBall(Model.Ball ball) {
        if (ball == null) {
            System.out.println("Controller: Intento de eliminar pelota nula");
            return;
        }

        if (!model.getBalls().contains(ball)) {
            System.out.println("Controller: La pelota no existe en el modelo");
            return;
        }

        System.out.println("Controller: Eliminando pelota - " + ball.toString());
        model.removeBall(ball);
        notifyMasterController("BALL_REMOVED", ball);
    }

    /**
     * Elimina una pelota por su índice
     */
    public void removeBallAtIndex(int index) {
        try {
            List<Model.Ball> balls = model.getBalls();
            if (index >= 0 && index < balls.size()) {
                Model.Ball ball = balls.get(index);
                removeBall(ball);
            } else {
                System.out.println("Controller: Índice de pelota inválido: " + index);
            }
        } catch (Exception e) {
            System.out.println("Controller: Error al eliminar pelota: " + e.getMessage());
        }
    }

    /**
     * Elimina todas las pelotas
     */
    public void removeAllBalls() {
        List<Model.Ball> balls = new ArrayList<>(model.getBalls());
        int count = balls.size();

        for (Model.Ball ball : balls) {
            model.removeBall(ball);
        }

        if (count > 0) {
            System.out.println("Controller: " + count + " pelotas eliminadas");
            notifyMasterController("BALLS_REMOVED_ALL", count);
        }
    }

    /**
     * Elimina pelotas fuera de los límites
     */
    public void removeBallsOutOfBounds() {
        List<Model.Ball> balls = new ArrayList<>(model.getBalls());
        int removed = 0;

        for (Model.Ball ball : balls) {
            if (ball.getX() < -100 || ball.getX() > model.getWidth() + 100 ||
                    ball.getY() < -100 || ball.getY() > model.getHeight() + 100) {
                model.removeBall(ball);
                removed++;
            }
        }

        if (removed > 0) {
            System.out.println("Controller: " + removed + " pelotas fuera de bordes eliminadas");
        }
    }

    public int getBallCount() {
        return model.getBalls().size();
    }

    // ==================== MÉTODOS PARA CONTROL DE CONEXIÓN ====================

    /**
     * MÉTODO CRÍTICO: Inicia la conexión con el peer
     * Este método es llamado desde Main cuando hay --connect
     */
    public void connectToPeer(String host, int port) {
        System.out.println("🔌 Controller: CONECTANDO A PEER " + host + ":" + port);

        if (isServerMode) {
            // Como servidor, esperamos conexiones
            System.out.println("   → Modo servidor: iniciando servidor");
            notifyMasterController("START_SERVER", new ConnectionInfo(host, port));
        } else {
            // Como cliente, iniciamos conexión
            System.out.println("   → Modo cliente: conectando a servidor");
            notifyMasterController("CONNECT_TO_SERVER", new ConnectionInfo(host, port));
        }
    }

    public void disconnectFromPeer() {
        System.out.println("Controller: Desconectando del peer");
        model.setConnected(false);
        model.setPeerAlive(false);
        notifyMasterController("DISCONNECT", null);
        view.showConnectionStatus(false);
    }

    // ==================== MÉTODOS DE HEALTH CHANNEL ====================

    private void handleHealthCheckTimeout() {
        System.out.println("Controller: HEALTH CHECK TIMEOUT");
        model.resetHealthCheck();
        model.setPeerAlive(false);
        model.setConnected(false);

        notifyMasterController("CONNECTION_FAILED", null);
        view.showConnectionError("Health check timeout - Connection lost");
    }

    public void sendHealthCheck() {
        System.out.println("Controller: Enviando health check");
        model.setHealthCheckPending(true);
        notifyMasterController("HEALTH_CHECK_REQUEST", null);
    }

    public void receiveHealthCheckResponse() {
        System.out.println("Controller: Health check response recibido");
        model.setHealthCheckPending(false);
        model.setPeerAlive(true);
        view.showConnectionStatus(true);
    }

    // ==================== MÉTODOS PARA RECIBIR PELOTAS DEL PEER ====================

    public void receiveBallFromPeer(Model.Ball ball) {
        if (ball == null) {
            System.out.println("Controller: Intento de recibir pelota nula del peer");
            return;
        }

        System.out.println("📦 Controller: Recibiendo pelota del peer - " + ball.toString());

        // Ajustar la posición de la pelota según el lado de entrada
        if (isServerMode) {
            // Servidor recibe pelota por borde izquierdo
            ball.setX(model.LEFT_BORDER + 1);
            System.out.println("   → Pelota posicionada en borde izquierdo (servidor)");
        } else {
            // Cliente recibe pelota por borde derecho
            ball.setX(model.RIGHT_BORDER - ball.getSize() - 1);
            System.out.println("   → Pelota posicionada en borde derecho (cliente)");
        }

        model.addBall(ball);
        view.showMessage("Ball received from peer");
    }

    // ==================== MANEJADORES DE PASO DE PELOTAS ====================

    private void handleBallPassedToClient() {
        if (!model.getBalls().isEmpty()) {
            // Buscar la pelota que está en el borde derecho
            for (Model.Ball ball : model.getBalls()) {
                if (ball.getX() >= model.RIGHT_BORDER - ball.getSize() - 5) {
                    System.out.println("🔄 Controller: Pelota pasando al CLIENTE - " + ball.toString());
                    notifyMasterController("BALL_TO_CLIENT", ball);
                    model.removeBall(ball);
                    break;
                }
            }
        }
    }

    private void handleBallPassedToServer() {
        if (!model.getBalls().isEmpty()) {
            // Buscar la pelota que está en el borde izquierdo
            for (Model.Ball ball : model.getBalls()) {
                if (ball.getX() <= model.LEFT_BORDER + 5) {
                    System.out.println("🔄 Controller: Pelota pasando al SERVIDOR - " + ball.toString());
                    notifyMasterController("BALL_TO_SERVER", ball);
                    model.removeBall(ball);
                    break;
                }
            }
        }
    }

    // ==================== MÉTODO DE NOTIFICACIÓN AL MASTERCONTROLLER ====================

    /**
     * MÉTODO CRÍTICO: Envía notificaciones al MasterController
     * Ahora verifica que masterController no sea null antes de enviar
     */
    private void notifyMasterController(String action, Object data) {
        System.out.println("Controller -> MasterController: " + action +
                (data != null ? " - " + data : ""));

        // ¡ESTA ES LA LÍNEA CRÍTICA PARA LA COMUNICACIÓN!
        if (masterController != null) {
            masterController.handleControllerAction(action, data);
            System.out.println("   ✅ Notificación enviada a MasterController");
        } else {
            System.out.println("   ⚠️ MasterController es NULL - notificación perdida");
        }
    }

    // ==================== MÉTODOS DE CALLBACK DESDE LA VISTA ====================

    public void onViewReady() {
        System.out.println("Controller: Vista lista");
        view.showMessage(isServerMode ? "Server mode ready" : "Client mode ready");
    }

    public void onConnectButtonClicked(String host, int port) {
        System.out.println("Controller: Botón CONECTAR pulsado - " + host + ":" + port);
        connectToPeer(host, port);
    }

    public void onDisconnectButtonClicked() {
        System.out.println("Controller: Botón DESCONECTAR pulsado");
        disconnectFromPeer();
    }

    public void onGenerateBallButtonClicked() {
        System.out.println("Controller: Botón GENERAR PELOTA pulsado");
        generateNewBall();
    }

    public void onExitButtonClicked() {
        System.out.println("Controller: Botón SALIR pulsado");
        stopApplication();
        System.exit(0);
    }

    // ==================== IMPLEMENTACIÓN DE OBSERVER ====================

    @Override
    public void update(Observable o, Object arg) {
        if (arg instanceof String) {
            String notification = (String) arg;
            System.out.println("📨 Controller: NOTIFICACIÓN del Model - " + notification);

            switch (notification) {
                case "BALL_ADDED":
                    System.out.println("   → Actualizando vista - pelota añadida (total: " +
                            getBallCount() + ")");
                    view.refreshBallDisplay();
                    break;

                case "BALL_REMOVED":
                    System.out.println("   → Actualizando vista - pelota eliminada (total: " +
                            getBallCount() + ")");
                    view.refreshBallDisplay();
                    break;

                case "BALL_UPDATED":
                case "BALLS_MOVED":
                    view.refreshBallDisplay();
                    break;

                case "BALL_PASSED_TO_CLIENT":
                    System.out.println("   → PROCESANDO paso de pelota al cliente");
                    handleBallPassedToClient();
                    view.refreshBallDisplay();
                    break;

                case "BALL_PASSED_TO_SERVER":
                    System.out.println("   → PROCESANDO paso de pelota al servidor");
                    handleBallPassedToServer();
                    view.refreshBallDisplay();
                    break;

                case "CONNECTION_CHANGED":
                    view.showConnectionStatus(model.isConnected());
                    break;

                case "PEER_STATUS_CHANGED":
                    view.showPeerStatus(model.isPeerAlive());
                    break;

                case "HEALTH_STATUS_CHANGED":
                    view.showHealthCheckStatus(model.isHealthCheckPending() ?
                            "En progreso..." : "Completado");
                    break;

                case "HEALTH_RESET":
                    view.showHealthCheckStatus("Reset");
                    break;

                case "ROLE_CHANGED":
                    view.showRole(model.isServer() ? "Server" : "Client");
                    break;

                default:
                    System.out.println("Controller: Notificación desconocida: " + notification);
            }
        }
    }

    // ==================== GETTERS ====================

    public boolean isServerMode() {
        return isServerMode;
    }

    public boolean isRunning() {
        return isRunning;
    }

    public int getGameLoopIterations() {
        return gameLoopIterations;
    }

    public MasterController getMasterController() {
        return masterController;
    }

    // ==================== CLASE AUXILIAR ====================

    public static class ConnectionInfo {
        public String host;
        public int port;

        public ConnectionInfo(String host, int port) {
            this.host = host;
            this.port = port;
        }

        @Override
        public String toString() {
            return host + ":" + port;
        }
    }
}