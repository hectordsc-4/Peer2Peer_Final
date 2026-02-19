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
    private static final long HEALTH_TIMEOUT = 5000; // 5 segundos

    // Contador de movimientos para depuración
    private int moveCount = 0;

    public Model() {
        this.balls = new ArrayList<>();
        this.isConnected = false;
        this.peerAlive = true;
        this.healthCheckPending = false;
        this.width = RIGHT_BORDER;
        this.height = BOTTOM_BORDER;
        this.isServer = false; // Valor por defecto

        System.out.println("🎯 Model: INICIALIZADO - Dimensiones: " + width + "x" + height);
        System.out.println("🎯 Model: Bordes - Izq: " + LEFT_BORDER + ", Der: " + RIGHT_BORDER +
                ", Sup: " + TOP_BORDER + ", Inf: " + BOTTOM_BORDER);
    }

    // ==================== MÉTODOS PARA GESTIÓN DE PELOTAS ====================

    public void addBall(Ball ball) {
        if (ball == null) {
            System.out.println("❌ Model: Intento de añadir pelota nula");
            return;
        }

        balls.add(ball);
        System.out.println("✅ Model: PELOTA AÑADIDA #" + balls.size() +
                " - Pos: (" + ball.getX() + "," + ball.getY() +
                ") Vel: (" + ball.getSpeedX() + "," + ball.getSpeedY() +
                ") Tamaño: " + ball.getSize());

        setChanged();
        notifyObservers("BALL_ADDED");
    }

    public void removeBall(Ball ball) {
        if (ball == null) {
            System.out.println("❌ Model: Intento de eliminar pelota nula");
            return;
        }

        if (balls.remove(ball)) {
            System.out.println("✅ Model: PELOTA ELIMINADA. Total restante: " + balls.size());
            setChanged();
            notifyObservers("BALL_REMOVED");
        } else {
            System.out.println("❌ Model: La pelota no existía en el modelo");
        }
    }

    public List<Ball> getBalls() {
        return new ArrayList<>(balls); // Devolver copia para evitar modificaciones externas
    }

    public void updateBallPosition(Ball ball, int newX, int newY) {
        if (ball == null) return;

        ball.setX(newX);
        ball.setY(newY);

        setChanged();
        notifyObservers("BALL_UPDATED");
    }

    /**
     * MÉTODO CRÍTICO: Mueve todas las pelotas y verifica colisiones
     * ESTE MÉTODO ES EL CORAZÓN DEL MOVIMIENTO
     */
    public void moveBalls() {
        moveCount++;

        if (balls.isEmpty()) {
            // System.out.println("Model: moveBalls() #" + moveCount + " - No hay pelotas");
            return;
        }

        System.out.println("\n🔄 Model: moveBalls() #" + moveCount + " - MOVIENDO " + balls.size() + " PELOTAS");

        boolean anyBallMoved = false;

        for (int i = 0; i < balls.size(); i++) {
            Ball ball = balls.get(i);

            int oldX = ball.getX();
            int oldY = ball.getY();
            int speedX = ball.getSpeedX();
            int speedY = ball.getSpeedY();

            System.out.println("   Pelota " + i + ": ANTES = (" + oldX + "," + oldY +
                    ") vel=(" + speedX + "," + speedY + ")");

            // Calcular nueva posición
            int newX = oldX + speedX;
            int newY = oldY + speedY;

            System.out.println("      Intentando mover a (" + newX + "," + newY + ")");

            // Verificar colisiones y actualizar posición
            checkBorderCollision(ball, newX, newY);

            // Verificar si realmente se movió
            if (ball.getX() != oldX || ball.getY() != oldY) {
                anyBallMoved = true;
                System.out.println("      ✅ Pelota " + i + " MOVIÓ a (" + ball.getX() + "," + ball.getY() + ")");
            } else {
                System.out.println("      ⚠️ Pelota " + i + " NO se movió");
            }
        }

        if (anyBallMoved) {
            setChanged();
            notifyObservers("BALLS_MOVED");
            System.out.println("   📢 NOTIFICACIÓN BALLS_MOVED enviada");
        } else {
            System.out.println("   ⚠️ Ninguna pelota se movió en esta iteración");
        }
    }

    /**
     * Verifica colisiones con los bordes y actualiza la posición y velocidad
     */
    private void checkBorderCollision(Ball ball, int newX, int newY) {
        int speedX = ball.getSpeedX();
        int speedY = ball.getSpeedY();
        int ballSize = ball.getSize();

        // Variables para la nueva posición
        int finalX = newX;
        int finalY = newY;

        // VERIFICAR COLISIONES HORIZONTALES (izquierda/derecha)
        if (newX <= LEFT_BORDER) {
            if (isServer) {
                // Servidor: rebote en borde izquierdo
                finalX = LEFT_BORDER;
                ball.setSpeedX(-speedX);
                System.out.println("      🔵 REBOTE: Borde izquierdo (servidor)");
            } else {
                // Cliente: pelota pasa al servidor por borde izquierdo
                finalX = RIGHT_BORDER - ballSize - 1;
                System.out.println("      🟢 TRANSFERENCIA: Pelota pasando al SERVIDOR");
                setChanged();
                notifyObservers("BALL_PASSED_TO_SERVER");
                // No cambiar velocidad porque la pelota se transferirá
            }
        } else if (newX >= RIGHT_BORDER - ballSize) {
            if (!isServer) {
                // Cliente: rebote en borde derecho
                finalX = RIGHT_BORDER - ballSize;
                ball.setSpeedX(-speedX);
                System.out.println("      🔴 REBOTE: Borde derecho (cliente)");
            } else {
                // Servidor: pelota pasa al cliente por borde derecho
                finalX = LEFT_BORDER + 1;
                System.out.println("      🟢 TRANSFERENCIA: Pelota pasando al CLIENTE");
                setChanged();
                notifyObservers("BALL_PASSED_TO_CLIENT");
                // No cambiar velocidad porque la pelota se transferirá
            }
        }

        // VERIFICAR COLISIONES VERTICALES (arriba/abajo) - igual para ambos
        if (newY <= TOP_BORDER) {
            finalY = TOP_BORDER;
            ball.setSpeedY(-speedY);
            System.out.println("      ⬆️ REBOTE: Borde superior");
        } else if (newY >= BOTTOM_BORDER - ballSize) {
            finalY = BOTTOM_BORDER - ballSize;
            ball.setSpeedY(-speedY);
            System.out.println("      ⬇️ REBOTE: Borde inferior");
        }

        // Actualizar posición final
        ball.setX(finalX);
        ball.setY(finalY);
    }

    // ==================== MÉTODOS PARA GENERACIÓN AUTOMÁTICA ====================

    /**
     * Genera una nueva pelota con posición y velocidad aleatorias
     */
    public void generateRandomBall() {
        // Posición aleatoria (evitando los bordes)
        int x = LEFT_BORDER + 50 + (int) (Math.random() * (width - 150));
        int y = TOP_BORDER + 50 + (int) (Math.random() * (height - 150));

        // Velocidad aleatoria (NUNCA CERO para que se muevan)
        int speedX = (int) (Math.random() * 8) + 2; // 2-9 píxeles por frame
        int speedY = (int) (Math.random() * 8) + 2; // 2-9 píxeles por frame

        // Dirección aleatoria (positiva o negativa)
        if (Math.random() < 0.5) speedX = -speedX;
        if (Math.random() < 0.5) speedY = -speedY;

        // Tamaño aleatorio
        int size = (int) (Math.random() * 30) + 20; // 20-50 píxeles

        Ball ball = new Ball(x, y, speedX, speedY, size);

        System.out.println("\n🎲 Model: GENERANDO NUEVA PELOTA - " + ball.toString());

        addBall(ball);
    }

    /**
     * Genera una pelota de prueba con movimiento garantizado
     */
    public void generateTestBall() {
        int x = 400;
        int y = 300;
        int speedX = 5;
        int speedY = 3;
        int size = 30;

        Ball ball = new Ball(x, y, speedX, speedY, size);

        System.out.println("\n🧪 Model: GENERANDO PELOTA DE PRUEBA - " + ball.toString());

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

    public void setServer(boolean server) {
        this.isServer = server;
        System.out.println("Model: Rol cambiado a " + (server ? "SERVIDOR" : "CLIENTE"));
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

    public void setPeerAlive(boolean peerAlive) {
        this.peerAlive = peerAlive;
        System.out.println("Model: Peer " + (peerAlive ? "VIVO" : "MUERTO"));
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

    /**
     * Limpia todas las pelotas
     */
    public void clearAllBalls() {
        int count = balls.size();
        balls.clear();
        System.out.println("Model: " + count + " pelotas eliminadas");
        setChanged();
        notifyObservers("BALL_REMOVED");
    }

    /**
     * Obtiene estadísticas del modelo
     */
    public String getStats() {
        StringBuilder sb = new StringBuilder();
        sb.append("📊 Model Stats:\n");
        sb.append("  Pelotas: ").append(balls.size()).append("\n");
        sb.append("  Movimientos: ").append(moveCount).append("\n");
        sb.append("  Rol: ").append(isServer ? "Servidor" : "Cliente").append("\n");
        sb.append("  Conectado: ").append(isConnected).append("\n");
        sb.append("  Peer vivo: ").append(peerAlive).append("\n");
        sb.append("  Health pending: ").append(healthCheckPending).append("\n");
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

            // Validar que la velocidad no sea cero
            if (speedX == 0) {
                this.speedX = 1;
                System.out.println("⚠️ Ball: speedX era 0, corregido a 1");
            }
            if (speedY == 0) {
                this.speedY = 1;
                System.out.println("⚠️ Ball: speedY era 0, corregido a 1");
            }
        }

        // Getters y setters
        public int getX() { return x; }
        public void setX(int x) { this.x = x; }

        public int getY() { return y; }
        public void setY(int y) { this.y = y; }

        public int getSpeedX() { return speedX; }
        public void setSpeedX(int speedX) {
            this.speedX = speedX;
            // Asegurar que nunca sea cero
            if (this.speedX == 0) this.speedX = 1;
        }

        public int getSpeedY() { return speedY; }
        public void setSpeedY(int speedY) {
            this.speedY = speedY;
            // Asegurar que nunca sea cero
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