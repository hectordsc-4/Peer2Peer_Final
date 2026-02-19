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

    // Referencia al MasterController
    private MasterController masterController;

    // Estadísticas
    private int gameLoopIterations = 0;

    public Controller(Model model, View view) {
        this.model = model;
        this.view = view;
        this.isRunning = true;

        model.addObserver(this);
        view.setController(this);

        System.out.println("🎮 Controller: INICIALIZADO");
    }

    /**
     * Establece la referencia al MasterController
     */
    public void setMasterController(MasterController masterController) {
        this.masterController = masterController;
        System.out.println("🎮 Controller: MasterController CONECTADO");
    }

    // ==================== MÉTODOS DE INICIALIZACIÓN ====================

    public void startApplication(boolean asServer) {
        this.isServerMode = asServer;
        model.setServer(asServer);

        System.out.println("🎮 Controller: INICIANDO APLICACIÓN en modo " +
                (asServer ? "SERVIDOR" : "CLIENTE"));

        view.createAndShowGUI();

        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        startGameLoop();

        model.setConnected(false);
        model.setPeerAlive(false);

        System.out.println("🎮 Controller: Aplicación iniciada");
    }

    private void startGameLoop() {
        System.out.println("🔥 Controller: INICIANDO GAMELOOP");

        if (gameTimer != null) {
            gameTimer.cancel();
        }

        gameTimer = new Timer();
        gameTimer.scheduleAtFixedRate(new TimerTask() {
            private int iteration = 0;

            @Override
            public void run() {
                iteration++;
                gameLoopIterations++;

                if (isRunning) {
                    try {
                        if (model.getBalls().size() > 0) {
                            model.moveBalls();
                        }

                        if (model.isHealthCheckTimeout()) {
                            handleHealthCheckTimeout();
                        }

                    } catch (Exception e) {
                        System.err.println("❌ Controller: Error en GameLoop: " + e.getMessage());
                    }
                }
            }
        }, 0, GAME_SPEED);
    }

    // ==================== MÉTODOS PARA CONEXIÓN ENTRE DISPOSITIVOS ====================

    /**
     * Inicia como servidor en el puerto especificado
     * AHORA LIMPIA LAS PELOTAS ANTES DE CAMBIAR DE ROL
     */
    public void startAsServer(int port) {
        System.out.println("\n🎮🔴 Controller: INICIANDO COMO SERVIDOR en puerto " + port);

        // 🟢🟢🟢 NUEVO: Limpiar pelotas antes de cambiar rol 🟢🟢🟢
        int ballCount = model.getBalls().size();
        if (ballCount > 0) {
            System.out.println("   ⚠️ Limpiando " + ballCount + " pelotas existentes antes de cambiar a SERVIDOR");
            removeAllBalls();
        }

        this.isServerMode = true;
        model.setServer(true);

        notifyMasterController("START_SERVER", new ConnectionInfo("0.0.0.0", port));

        view.showMessage("Servidor iniciado en puerto " + port);
        view.showRole("Servidor");
    }

    /**
     * Conecta como cliente a un servidor remoto
     * AHORA LIMPIA LAS PELOTAS ANTES DE CAMBIAR DE ROL
     */
    public void connectToServer(String host, int port) {
        System.out.println("\n🎮🔵 Controller: CONECTANDO COMO CLIENTE a " + host + ":" + port);

        // 🟢🟢🟢 NUEVO: Limpiar pelotas antes de cambiar rol 🟢🟢🟢
        int ballCount = model.getBalls().size();
        if (ballCount > 0) {
            System.out.println("   ⚠️ Limpiando " + ballCount + " pelotas existentes antes de cambiar a CLIENTE");
            removeAllBalls();
        }

        this.isServerMode = false;
        model.setServer(false);

        if (host == null || host.trim().isEmpty()) {
            view.showConnectionError("La IP del servidor no puede estar vacía");
            return;
        }

        notifyMasterController("CONNECT_TO_SERVER", new ConnectionInfo(host, port));

        view.showMessage("Conectando a " + host + ":" + port + "...");
        view.showRole("Cliente");
    }

    public void disconnectFromPeer() {
        System.out.println("Controller: Desconectando del peer");
        model.setConnected(false);
        model.setPeerAlive(false);
        notifyMasterController("DISCONNECT", null);
        view.showConnectionStatus(false);
        view.showMessage("Desconectado");
    }

    // ==================== MÉTODOS DE GESTIÓN DE PELOTAS ====================

    public void generateNewBall() {
        System.out.println("\n🎯 Controller: GENERANDO NUEVA PELOTA");
        model.generateRandomBall();
        notifyMasterController("BALL_GENERATED", null);
    }

    public void removeBall(Model.Ball ball) {
        if (ball == null) return;

        if (model.getBalls().contains(ball)) {
            model.removeBall(ball);
            notifyMasterController("BALL_REMOVED", ball);
        }
    }

    /**
     * ELIMINA TODAS LAS PELOTAS (útil al cambiar de rol)
     */
    public void removeAllBalls() {
        List<Model.Ball> balls = new ArrayList<>(model.getBalls());
        int count = balls.size();

        for (Model.Ball ball : balls) {
            model.removeBall(ball);
        }

        if (count > 0) {
            System.out.println("   🧹 Controller: " + count + " pelotas eliminadas");
            notifyMasterController("BALLS_REMOVED_ALL", count);
        }
    }

    public int getBallCount() {
        return model.getBalls().size();
    }

    // ==================== MÉTODOS DE HEALTH CHANNEL ====================

    private void handleHealthCheckTimeout() {
        System.out.println("⚠️ Controller: HEALTH CHECK TIMEOUT");
        model.resetHealthCheck();
        model.setPeerAlive(false);
        model.setConnected(false);

        notifyMasterController("CONNECTION_FAILED", null);
        view.showConnectionError("Health check timeout - Connection lost");
    }

    public void sendHealthCheck() {
        model.setHealthCheckPending(true);
        notifyMasterController("HEALTH_CHECK_REQUEST", null);
    }

    public void receiveHealthCheckResponse() {
        model.setHealthCheckPending(false);
        model.setPeerAlive(true);
        view.showConnectionStatus(true);
    }

    // ==================== RECEPCIÓN DE PELOTAS DEL PEER ====================

    /**
     * MÉTODO CRÍTICO: Recibe una pelota del otro dispositivo
     */
    public void receiveBallFromPeer(Model.Ball ball) {
        if (ball == null) {
            System.out.println("❌ Controller: Intento de recibir pelota nula");
            return;
        }

        System.out.println("\n📦 Controller: RECIBIENDO PELOTA DEL PEER");
        System.out.println("   Pelota: " + ball);
        System.out.println("   Rol actual: " + (isServerMode ? "SERVIDOR" : "CLIENTE"));

        // Ajustar la posición según el rol (DÓNDE APARECE)
        if (isServerMode) {
            // 🔴 SERVIDOR: Las pelotas del cliente APARECEN por borde IZQUIERDO
            ball.setX(model.LEFT_BORDER + 1);
            System.out.println("   → Aparece en borde IZQUIERDO (servidor)");
        } else {
            // 🔵 CLIENTE: Las pelotas del servidor APARECEN por borde DERECHO
            ball.setX(model.RIGHT_BORDER - ball.getSize() - 1);
            System.out.println("   → Aparece en borde DERECHO (cliente)");
        }

        // Asegurar que la pelota está dentro de los límites verticales
        if (ball.getY() < model.TOP_BORDER) ball.setY(model.TOP_BORDER + 1);
        if (ball.getY() > model.BOTTOM_BORDER - ball.getSize())
            ball.setY(model.BOTTOM_BORDER - ball.getSize() - 1);

        // Añadir la pelota al modelo
        model.addBall(ball);
        view.showMessage("Pelota recibida del peer");

        System.out.println("   ✅ Pelota añadida al modelo. Total: " + model.getBalls().size());
    }

    // ==================== NOTIFICACIONES AL MASTERCONTROLLER ====================

    private void notifyMasterController(String action, Object data) {
        System.out.println("Controller → MasterController: " + action);

        if (masterController != null) {
            masterController.handleControllerAction(action, data);
        } else {
            System.out.println("   ⚠️ MasterController es NULL");
        }
    }

    // ==================== CALLBACKS DE LA VISTA ====================

    public void onViewReady() {
        System.out.println("Controller: Vista lista");
        view.showMessage("Selecciona modo (Servidor/Cliente) y puerto");
    }

    public void onConnectButtonClicked(String host, int port) {
        connectToServer(host, port);
    }

    public void onDisconnectButtonClicked() {
        disconnectFromPeer();
    }

    public void onGenerateBallButtonClicked() {
        generateNewBall();
    }

    public void onExitButtonClicked() {
        stopApplication();
        System.exit(0);
    }

    public void stopApplication() {
        isRunning = false;
        if (gameTimer != null) {
            gameTimer.cancel();
        }
        removeAllBalls();
        notifyMasterController("APPLICATION_STOPPED", null);
    }

    // ==================== OBSERVER - RECIBE NOTIFICACIONES DEL MODEL ====================

    @Override
    public void update(Observable o, Object arg) {
        if (arg instanceof String) {
            String notification = (String) arg;

            switch (notification) {
                case "BALL_ADDED":
                    System.out.println("📨 Controller: Notificación - PELOTA AÑADIDA");
                    view.refreshBallDisplay();
                    break;

                case "BALL_REMOVED":
                    System.out.println("📨 Controller: Notificación - PELOTA ELIMINADA");
                    view.refreshBallDisplay();
                    break;

                case "BALL_UPDATED":
                case "BALLS_MOVED":
                    view.refreshBallDisplay();
                    break;

                // ===== NOTIFICACIONES CRÍTICAS DE TRANSFERENCIA =====
                case "BALL_PASSED_TO_CLIENT":
                    System.out.println("\n🔄 Controller: NOTIFICACIÓN - Pelota PASANDO AL CLIENTE");
                    handleBallPassedToClient();
                    view.refreshBallDisplay();
                    break;

                case "BALL_PASSED_TO_SERVER":
                    System.out.println("\n🔄 Controller: NOTIFICACIÓN - Pelota PASANDO AL SERVIDOR");
                    handleBallPassedToServer();
                    view.refreshBallDisplay();
                    break;

                case "CONNECTION_CHANGED":
                    view.showConnectionStatus(model.isConnected());
                    break;

                case "PEER_STATUS_CHANGED":
                    view.showPeerStatus(model.isPeerAlive());
                    break;

                case "ROLE_CHANGED":
                    view.showRole(model.isServer() ? "Servidor" : "Cliente");
                    break;

                case "HEALTH_STATUS_CHANGED":
                    view.showHealthCheckStatus(model.isHealthCheckPending() ?
                            "En progreso..." : "Completado");
                    break;

                case "HEALTH_RESET":
                    view.showHealthCheckStatus("Reset");
                    break;

                default:
                    System.out.println("📨 Controller: Notificación desconocida: " + notification);
            }
        }
    }

    // ==================== MANEJO DE TRANSFERENCIA DE PELOTAS ====================

    /**
     * Maneja cuando una pelota pasa al CLIENTE (desde el servidor)
     */
    private void handleBallPassedToClient() {
        System.out.println("🔴 Controller: Buscando pelota para enviar al CLIENTE");

        // Buscar la pelota que está en el borde derecho (la que debe transferirse)
        List<Model.Ball> balls = model.getBalls();
        Model.Ball ballToSend = null;

        for (Model.Ball ball : balls) {
            if (ball.getX() >= model.RIGHT_BORDER - ball.getSize() - 5) {
                ballToSend = ball;
                break;
            }
        }

        if (ballToSend != null) {
            System.out.println("   → Pelota ENCONTRADA en borde derecho: " + ballToSend);
            System.out.println("   → Notificando a MasterController para enviar al CLIENTE");

            // Notificar al MasterController para que envíe la pelota
            notifyMasterController("BALL_TO_CLIENT", ballToSend);

            // Eliminar la pelota del modelo local (ya se transfirió)
            model.removeBall(ballToSend);
            System.out.println("   → Pelota ELIMINADA del modelo local");
        } else {
            System.out.println("   ⚠️ No se encontró pelota en borde derecho");
        }
    }

    /**
     * Maneja cuando una pelota pasa al SERVIDOR (desde el cliente)
     */
    private void handleBallPassedToServer() {
        System.out.println("🔵 Controller: Buscando pelota para enviar al SERVIDOR");

        // Buscar la pelota que está en el borde izquierdo (la que debe transferirse)
        List<Model.Ball> balls = model.getBalls();
        Model.Ball ballToSend = null;

        for (Model.Ball ball : balls) {
            if (ball.getX() <= model.LEFT_BORDER + 5) {
                ballToSend = ball;
                break;
            }
        }

        if (ballToSend != null) {
            System.out.println("   → Pelota ENCONTRADA en borde izquierdo: " + ballToSend);
            System.out.println("   → Notificando a MasterController para enviar al SERVIDOR");

            // Notificar al MasterController para que envíe la pelota
            notifyMasterController("BALL_TO_SERVER", ballToSend);

            // Eliminar la pelota del modelo local (ya se transfirió)
            model.removeBall(ballToSend);
            System.out.println("   → Pelota ELIMINADA del modelo local");
        } else {
            System.out.println("   ⚠️ No se encontró pelota en borde izquierdo");
        }
    }

    // ==================== GETTERS ====================

    public boolean isServerMode() {
        return isServerMode;
    }

    public MasterController getMasterController() {
        return masterController;
    }

    public int getGameLoopIterations() {
        return gameLoopIterations;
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