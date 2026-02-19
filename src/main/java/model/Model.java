package model;

import java.util.ArrayList;
import java.util.List;
import java.util.Observable;

public class Model extends Observable {

    // Constantes para los bordes
    public static final int LEFT_BORDER = 0;
    public static final int RIGHT_BORDER = 800;
    public static final int TOP_BORDER = 0;
    public static final int BOTTOM_BORDER = 600;

    // Estado de la aplicación
    private boolean isServer;
    private boolean isConnected;
    private boolean peerAlive;

    // Lista de pelotas
    private List<Ball> balls;

    // Dimensiones del área de juego
    private int width;
    private int height;

    // Estados para el HealthChannel
    private boolean healthCheckPending;
    private long lastHealthCheckTime;
    private static final long HEALTH_TIMEOUT = 5000;

    // Contador de movimientos
    private int moveCount = 0;

    public Model() {
        this.balls = new ArrayList<>();
        this.isConnected = false;
        this.peerAlive = true;
        this.healthCheckPending = false;
        this.width = RIGHT_BORDER;
        this.height = BOTTOM_BORDER;
        this.isServer = false;

        System.out.println("🎯 Model: INICIALIZADO");
        printTransferRules();
    }

    private void printTransferRules() {
        System.out.println("\n📋 REGLAS DE TRANSFERENCIA:");
        System.out.println("   CLIENTE:  → Borde IZQUIERDO: PELOTA SE VA (al servidor)");
        System.out.println("   CLIENTE:  → Borde DERECHO:  Rebota (punto de entrada)");
        System.out.println("   SERVIDOR: → Borde IZQUIERDO: Rebota (punto de entrada)");
        System.out.println("   SERVIDOR: → Borde DERECHO:  PELOTA SE VA (al cliente)\n");
    }

    // ==================== MÉTODOS PARA GESTIÓN DE PELOTAS ====================

    public void addBall(Ball ball) {
        if (ball == null) return;

        balls.add(ball);
        System.out.println("✅ Model: PELOTA AÑADIDA #" + balls.size() +
                " - " + ball + " Rol: " + (isServer ? "SERVIDOR" : "CLIENTE"));

        setChanged();
        notifyObservers("BALL_ADDED");
    }

    public void removeBall(Ball ball) {
        if (ball == null) return;

        if (balls.remove(ball)) {
            System.out.println("🗑️ Model: PELOTA ELIMINADA. Total: " + balls.size());
            setChanged();
            notifyObservers("BALL_REMOVED");
        }
    }

    public List<Ball> getBalls() {
        return new ArrayList<>(balls);
    }

    /**
     * ELIMINA TODAS LAS PELOTAS (útil al cambiar de rol)
     */
    public void clearAllBalls() {
        int count = balls.size();
        if (count > 0) {
            balls.clear();
            System.out.println("🧹 Model: " + count + " pelotas ELIMINadas por cambio de rol");
            setChanged();
            notifyObservers("BALL_REMOVED");
        }
    }

    /**
     * MUEVE TODAS LAS PELOTAS Y VERIFICA COLISIONES
     */
    public void moveBalls() {
        moveCount++;

        if (balls.isEmpty()) return;

        boolean ballMoved = false;

        // IMPORTANTE: Iterar sobre copia para evitar ConcurrentModificationException
        List<Ball> ballsCopy = new ArrayList<>(balls);

        for (Ball ball : ballsCopy) {
            int oldX = ball.getX();
            int oldY = ball.getY();

            int newX = oldX + ball.getSpeedX();
            int newY = oldY + ball.getSpeedY();

            // Verificar colisiones - esto puede NOTIFICAR y NO actualizar posición
            // si la pelota debe transferirse
            boolean shouldContinue = checkBorderCollision(ball, newX, newY);

            // Si checkBorderCollision devolvió false, la pelota fue eliminada o transferida
            if (!shouldContinue) {
                continue;
            }

            // Solo considerar movido si la pelota sigue existiendo y cambió posición
            if (balls.contains(ball) && (ball.getX() != oldX || ball.getY() != oldY)) {
                ballMoved = true;
            }
        }

        if (ballMoved) {
            setChanged();
            notifyObservers("BALLS_MOVED");
        }
    }

    /**
     * VERIFICA COLISIONES CON LOS BORDES
     *
     * 📍 REGLAS DEFINITIVAS:
     *
     * CLIENTE:
     *   - Borde IZQUIERDO: LA PELOTA SE VA (DESAPARECE, notifica para enviar al servidor)
     *   - Borde DERECHO:    Rebota normal (aquí es donde APARECEN las del servidor)
     *
     * SERVIDOR:
     *   - Borde IZQUIERDO:  Rebota normal (aquí es donde APARECEN las del cliente)
     *   - Borde DERECHO:    LA PELOTA SE VA (DESAPARECE, notifica para enviar al cliente)
     *
     * @return true si la pelota sigue en el modelo, false si fue eliminada/transferida
     */
    private boolean checkBorderCollision(Ball ball, int newX, int newY) {
        int speedX = ball.getSpeedX();
        int speedY = ball.getSpeedY();
        int ballSize = ball.getSize();

        int finalX = newX;
        int finalY = newY;

        // ============================================================
        // COLISIONES HORIZONTALES - LÓGICA DEFINITIVA
        // ============================================================

        // 📍 CASO 1: BORDE IZQUIERDO
        if (newX <= LEFT_BORDER) {
            if (isServer) {
                // 🔴 SERVIDOR: Rebota en borde izquierdo (AQUÍ APARECEN las del cliente)
                finalX = LEFT_BORDER;
                ball.setSpeedX(-speedX);
                System.out.println("   → [SERVIDOR] Rebote en borde IZQUIERDO (punto de entrada de clientes)");
            } else {
                // 🔵 CLIENTE: DESAPARECE por borde izquierdo (VA AL SERVIDOR)
                System.out.println("   🚪🔵 [CLIENTE] PELOTA DESAPARECE por borde IZQUIERDO → Notificando al SERVIDOR");
                setChanged();
                notifyObservers("BALL_PASSED_TO_SERVER");
                // NO actualizamos posición, la pelota se eliminará en el Controller
                return false; // Indicar que la pelota ya no debe procesarse más
            }
        }
        // 📍 CASO 2: BORDE DERECHO
        else if (newX >= RIGHT_BORDER - ballSize) {
            if (!isServer) {
                // 🔵 CLIENTE: Rebota en borde derecho (AQUÍ APARECEN las del servidor)
                finalX = RIGHT_BORDER - ballSize;
                ball.setSpeedX(-speedX);
                System.out.println("   → [CLIENTE] Rebote en borde DERECHO (punto de entrada de servidores)");
            } else {
                // 🔴 SERVIDOR: DESAPARECE por borde derecho (VA AL CLIENTE)
                System.out.println("   🚪🔴 [SERVIDOR] PELOTA DESAPARECE por borde DERECHO → Notificando al CLIENTE");
                setChanged();
                notifyObservers("BALL_PASSED_TO_CLIENT");
                // NO actualizamos posición, la pelota se eliminará en el Controller
                return false; // Indicar que la pelota ya no debe procesarse más
            }
        }

        // ============================================================
        // COLISIONES VERTICALES (igual para ambos)
        // ============================================================

        if (newY <= TOP_BORDER) {
            finalY = TOP_BORDER;
            ball.setSpeedY(-speedY);
            System.out.println("   → Rebote en borde SUPERIOR");
        } else if (newY >= BOTTOM_BORDER - ballSize) {
            finalY = BOTTOM_BORDER - ballSize;
            ball.setSpeedY(-speedY);
            System.out.println("   → Rebote en borde INFERIOR");
        }

        // Actualizar posición final (solo si la pelota no fue eliminada)
        if (balls.contains(ball)) {
            ball.setX(finalX);
            ball.setY(finalY);
        }

        return true; // La pelota sigue en el modelo
    }

    // ==================== MÉTODOS PARA GENERACIÓN DE PELOTAS ====================

    /**
     * Genera una nueva pelota con posición y velocidad aleatorias
     */
    public void generateRandomBall() {
        int x = LEFT_BORDER + 50 + (int) (Math.random() * (width - 150));
        int y = TOP_BORDER + 50 + (int) (Math.random() * (height - 150));

        int speedX = (int) (Math.random() * 8) + 2;
        int speedY = (int) (Math.random() * 8) + 2;

        if (Math.random() < 0.5) speedX = -speedX;
        if (Math.random() < 0.5) speedY = -speedY;

        int size = (int) (Math.random() * 30) + 20;

        Ball ball = new Ball(x, y, speedX, speedY, size);

        System.out.println("\n🎲 Model: GENERANDO NUEVA PELOTA - " + ball);
        addBall(ball);
    }

    /**
     * Genera una pelota que irá hacia el borde de transferencia
     * @param direction "left" para ir a la izquierda, "right" para ir a la derecha
     */
    public void generateTransferBall(String direction) {
        int x, y, speedX, speedY;

        if (direction.equalsIgnoreCase("left")) {
            // Pelota que va hacia la izquierda (para probar transferencia cliente→servidor)
            x = 200;
            y = 300;
            speedX = -5;
            speedY = 2;
            System.out.println("   🎯 Dirección: IZQUIERDA (probando transferencia CLIENTE → SERVIDOR)");
        } else {
            // Pelota que va hacia la derecha (para probar transferencia servidor→cliente)
            x = 600;
            y = 300;
            speedX = 5;
            speedY = 2;
            System.out.println("   🎯 Dirección: DERECHA (probando transferencia SERVIDOR → CLIENTE)");
        }

        int size = 30;
        Ball ball = new Ball(x, y, speedX, speedY, size);

        System.out.println("\n🧪 Model: GENERANDO PELOTA DE TRANSFERENCIA - " + ball);
        addBall(ball);
    }

    /**
     * Genera una pelota de prueba en el centro
     */
    public void generateTestBall() {
        int x = 400;
        int y = 300;
        int speedX = 5;
        int speedY = 3;
        int size = 30;

        Ball ball = new Ball(x, y, speedX, speedY, size);

        System.out.println("\n🧪 Model: GENERANDO PELOTA DE PRUEBA - " + ball);
        addBall(ball);
    }

    // ==================== MÉTODOS PARA HEALTHCHANNEL ====================

    public void setHealthCheckPending(boolean pending) {
        this.healthCheckPending = pending;
        if (pending) {
            this.lastHealthCheckTime = System.currentTimeMillis();
        }
        setChanged();
        notifyObservers("HEALTH_STATUS_CHANGED");
    }

    public boolean isHealthCheckPending() {
        return healthCheckPending;
    }

    public boolean isHealthCheckTimeout() {
        return healthCheckPending &&
                (System.currentTimeMillis() - lastHealthCheckTime) > HEALTH_TIMEOUT;
    }

    public void resetHealthCheck() {
        this.healthCheckPending = false;
        setChanged();
        notifyObservers("HEALTH_RESET");
    }

    // ==================== GETTERS Y SETTERS ====================

    public boolean isServer() {
        return isServer;
    }

    /**
     * CAMBIA EL ROL Y LIMPIA LAS PELOTAS EXISTENTES
     * Esto es crucial para evitar comportamientos híbridos al cambiar de rol
     */
    public void setServer(boolean server) {
        String oldRole = isServer ? "SERVIDOR" : "CLIENTE";
        String newRole = server ? "SERVIDOR" : "CLIENTE";

        System.out.println("\n🔴🔵 Model: CAMBIANDO ROL DE " + oldRole + " A " + newRole);

        // 🟢🟢🟢 CRÍTICO: Limpiar pelotas al cambiar de rol 🟢🟢🟢
        int numBalls = balls.size();
        if (numBalls > 0) {
            System.out.println("   ⚠️ LIMPIANDO " + numBalls + " pelotas existentes por cambio de rol");
            System.out.println("   (Las pelotas viejas no pueden mantener el mismo comportamiento)");
            balls.clear();
            setChanged();
            notifyObservers("BALL_REMOVED");
        }

        this.isServer = server;

        printTransferRules();
        setChanged();
        notifyObservers("ROLE_CHANGED");
    }

    public boolean isConnected() {
        return isConnected;
    }

    public void setConnected(boolean connected) {
        this.isConnected = connected;
        System.out.println("Model: Estado de conexión: " + (connected ? "CONECTADO" : "DESCONECTADO"));
        setChanged();
        notifyObservers("CONNECTION_CHANGED");
    }

    public boolean isPeerAlive() {
        return peerAlive;
    }

    public void setPeerAlive(boolean alive) {
        this.peerAlive = alive;
        setChanged();
        notifyObservers("PEER_STATUS_CHANGED");
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    // ==================== MÉTODOS DE UTILIDAD ====================

    public String getStats() {
        StringBuilder sb = new StringBuilder();
        sb.append("📊 Model Stats:\n");
        sb.append("  Pelotas: ").append(balls.size()).append("\n");
        sb.append("  Movimientos: ").append(moveCount).append("\n");
        sb.append("  Rol: ").append(isServer ? "SERVIDOR" : "CLIENTE").append("\n");
        sb.append("  Reglas:\n");
        if (isServer) {
            sb.append("    • Borde IZQUIERDO: Rebota (entrada de clientes)\n");
            sb.append("    • Borde DERECHO:   PELOTA SE VA → al CLIENTE\n");
        } else {
            sb.append("    • Borde IZQUIERDO: PELOTA SE VA → al SERVIDOR\n");
            sb.append("    • Borde DERECHO:   Rebota (entrada de servidores)\n");
        }
        sb.append("  Conectado: ").append(isConnected ? "SÍ" : "NO").append("\n");
        sb.append("  Peer vivo: ").append(peerAlive ? "SÍ" : "NO").append("\n");
        return sb.toString();
    }

    // ==================== CLASE INTERNA BALL ====================

    public static class Ball {
        private int x;
        private int y;
        private int speedX;
        private int speedY;
        private int size;

        public Ball(int x, int y, int speedX, int speedY, int size) {
            this.x = x;
            this.y = y;
            this.speedX = speedX;
            this.speedY = speedY;
            this.size = size;

            if (speedX == 0) this.speedX = 1;
            if (speedY == 0) this.speedY = 1;
        }

        public int getX() { return x; }
        public void setX(int x) { this.x = x; }

        public int getY() { return y; }
        public void setY(int y) { this.y = y; }

        public int getSpeedX() { return speedX; }
        public void setSpeedX(int speedX) {
            this.speedX = speedX;
            if (this.speedX == 0) this.speedX = 1;
        }

        public int getSpeedY() { return speedY; }
        public void setSpeedY(int speedY) {
            this.speedY = speedY;
            if (this.speedY == 0) this.speedY = 1;
        }

        public int getSize() { return size; }
        public void setSize(int size) { this.size = size; }

        @Override
        public String toString() {
            return String.format("Ball[x=%d, y=%d, vx=%d, vy=%d, size=%d]",
                    x, y, speedX, speedY, size);
        }
    }
}