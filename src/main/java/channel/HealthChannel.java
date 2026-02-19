package channel;

import mastercontroller.MasterController;
import coms.Coms;

import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicBoolean;

public class HealthChannel {

    private MasterController masterController;
    private Channel channel;
    private Coms coms;

    // Estados del HealthChannel
    private AtomicBoolean healthCheckPending;
    private AtomicBoolean peerResponding;
    private long lastHealthCheckTime;
    private long lastHealthResponseTime;

    // Configuración de timeouts
    private static final long HEALTH_CHECK_INTERVAL = 3000; // 3 segundos
    private static final long HEALTH_RESPONSE_TIMEOUT = 5000; // 5 segundos
    private static final long MAX_CONSECUTIVE_FAILURES = 3;

    // Contadores de fallos
    private int consecutiveFailures;
    private int totalChecksSent;
    private int totalResponsesReceived;
    private int totalTimeouts;

    // Timer para health checks periódicos
    private Timer healthTimer;
    private boolean timerRunning;

    // Lock para operaciones concurrentes
    private final Object lock = new Object();

    public HealthChannel(MasterController masterController) {
        this.masterController = masterController;
        this.healthCheckPending = new AtomicBoolean(false);
        this.peerResponding = new AtomicBoolean(true);
        this.consecutiveFailures = 0;
        this.totalChecksSent = 0;
        this.totalResponsesReceived = 0;
        this.totalTimeouts = 0;
        this.timerRunning = false;
    }

    // Métodos para establecer referencias
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    public void setComs(Coms coms) {
        this.coms = coms;
    }

    // ==================== MÉTODOS DE CONTROL DEL HEALTH CHANNEL ====================

    /**
     * Inicia el monitoreo de salud periódico
     */
    public void startHealthMonitoring() {
        synchronized (lock) {
            if (timerRunning) {
                return;
            }

            healthTimer = new Timer("HealthChannel-Timer");
            healthTimer.scheduleAtFixedRate(new TimerTask() {
                @Override
                public void run() {
                    performScheduledHealthCheck();
                }
            }, HEALTH_CHECK_INTERVAL, HEALTH_CHECK_INTERVAL);

            timerRunning = true;
            System.out.println("HealthChannel: Monitoreo de salud iniciado");
        }
    }

    /**
     * Detiene el monitoreo de salud
     */
    public void stopHealthMonitoring() {
        synchronized (lock) {
            if (healthTimer != null) {
                healthTimer.cancel();
                healthTimer = null;
            }
            timerRunning = false;
            resetHealthState();
            System.out.println("HealthChannel: Monitoreo de salud detenido");
        }
    }

    /**
     * Resetea el estado de salud
     */
    private void resetHealthState() {
        healthCheckPending.set(false);
        peerResponding.set(true);
        consecutiveFailures = 0;
        lastHealthCheckTime = 0;
        lastHealthResponseTime = 0;
    }

    // ==================== MÉTODOS DE HEALTH CHECK ====================

    /**
     * Realiza un health check programado
     */
    private void performScheduledHealthCheck() {
        // Solo realizar health check si hay conexión
        if (channel != null && channel.isConnected()) {
            // Verificar si hay un health check pendiente que ha expirado
            checkPendingHealthTimeout();

            // Enviar nuevo health check si no hay ninguno pendiente
            if (!healthCheckPending.get()) {
                sendHealthCheck();
            }
        }
    }

    /**
     * Envía una petición de health check
     */
    public void sendHealthCheck() {
        if (channel == null || !channel.isConnected()) {
            System.out.println("HealthChannel: No se puede enviar health check - sin conexión");
            return;
        }

        // Crear mensaje de health check (cabecera 1)
        byte[] healthMessage = new byte[1];
        healthMessage[0] = 1; // Tipo 1 = Pregunta de health check

        // Enviar a través de Coms (prioritario)
        if (coms != null) {
            boolean sent = coms.sendPriorityMessage(healthMessage);

            if (sent) {
                onHealthCheckSent();
            } else {
                System.out.println("HealthChannel: Error al enviar health check");
            }
        }
    }

    /**
     * Callback cuando se envía un health check
     */
    public void onHealthCheckSent() {
        healthCheckPending.set(true);
        lastHealthCheckTime = System.currentTimeMillis();
        totalChecksSent++;

        System.out.println("HealthChannel: Health check enviado #" + totalChecksSent);

        // Notificar al MasterController
        if (masterController != null) {
            // Podríamos notificar que se envió un health check
        }
    }

    /**
     * Callback cuando se recibe un mensaje de health check
     */
    public void onHealthCheckReceived(byte header) {
        if (header == 1) {
            // Recibida pregunta de health check
            System.out.println("HealthChannel: Recibida pregunta de health check");

            // Enviar respuesta automáticamente
            sendHealthCheckResponse();

        } else if (header == 2) {
            // Recibida respuesta de health check
            onHealthCheckResponse();
        }
    }

    /**
     * Envía respuesta a health check
     */
    private void sendHealthCheckResponse() {
        if (channel == null || !channel.isConnected()) {
            return;
        }

        byte[] responseMessage = new byte[1];
        responseMessage[0] = 2; // Tipo 2 = Respuesta de health check

        if (coms != null) {
            coms.sendPriorityMessage(responseMessage);
            System.out.println("HealthChannel: Respuesta de health check enviada");
        }
    }

    /**
     * Procesa una respuesta de health check
     */
    public void onHealthCheckResponse() {
        synchronized (lock) {
            healthCheckPending.set(false);
            peerResponding.set(true);
            consecutiveFailures = 0;
            lastHealthResponseTime = System.currentTimeMillis();
            totalResponsesReceived++;

            System.out.println("HealthChannel: Health check respondido correctamente");
        }
    }

    /**
     * Recibe un health check (método público para ser llamado desde Channel/Coms)
     */
    public void receiveHealthCheck() {
        onHealthCheckResponse();
    }

    // ==================== MÉTODOS DE VERIFICACIÓN DE TIMEOUT ====================

    /**
     * Verifica si hay un health check pendiente que ha excedido el timeout
     */
    private void checkPendingHealthTimeout() {
        if (healthCheckPending.get()) {
            long elapsed = System.currentTimeMillis() - lastHealthCheckTime;

            if (elapsed > HEALTH_RESPONSE_TIMEOUT) {
                handleHealthCheckTimeout();
            }
        }
    }

    /**
     * Maneja un timeout de health check
     */
    private void handleHealthCheckTimeout() {
        synchronized (lock) {
            consecutiveFailures++;
            totalTimeouts++;

            System.out.println("HealthChannel: TIMEOUT #" + consecutiveFailures +
                    " - No respuesta en " + HEALTH_RESPONSE_TIMEOUT + "ms");

            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                // Múltiples fallos consecutivos - considerar peer muerto
                handlePeerFailure();
            } else {
                // Reintentar health check
                healthCheckPending.set(false);
                sendHealthCheck();
            }
        }
    }

    /**
     * Maneja fallo del peer (múltiples timeouts)
     */
    private void handlePeerFailure() {
        System.out.println("HealthChannel: PEER NO RESPONDE - " + consecutiveFailures +
                " fallos consecutivos");

        peerResponding.set(false);

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onHealthCheckTimeout();
        }

        // Resetear contadores pero mantener registro del fallo
        healthCheckPending.set(false);
    }

    // ==================== MÉTODOS DE CONSULTA ====================

    /**
     * Verifica si el peer está respondiendo
     */
    public boolean isPeerAlive() {
        return peerResponding.get();
    }

    /**
     * Verifica si hay un health check pendiente
     */
    public boolean isHealthCheckPending() {
        return healthCheckPending.get();
    }

    /**
     * Obtiene el tiempo desde el último health check exitoso
     */
    public long getTimeSinceLastResponse() {
        if (lastHealthResponseTime == 0) {
            return -1;
        }
        return System.currentTimeMillis() - lastHealthResponseTime;
    }

    /**
     * Obtiene el tiempo desde el último health check enviado
     */
    public long getTimeSinceLastCheck() {
        if (lastHealthCheckTime == 0) {
            return -1;
        }
        return System.currentTimeMillis() - lastHealthCheckTime;
    }

    // ==================== MÉTODOS DE ESTADÍSTICAS ====================

    /**
     * Obtiene estadísticas del health channel
     */
    public String getStats() {
        StringBuilder stats = new StringBuilder();
        stats.append("HealthChannel Stats:\n");
        stats.append("  Checks enviados: ").append(totalChecksSent).append("\n");
        stats.append("  Respuestas recibidas: ").append(totalResponsesReceived).append("\n");
        stats.append("  Timeouts: ").append(totalTimeouts).append("\n");
        stats.append("  Fallos consecutivos: ").append(consecutiveFailures).append("\n");
        stats.append("  Peer responde: ").append(peerResponding.get() ? "Sí" : "No").append("\n");
        stats.append("  Health pendiente: ").append(healthCheckPending.get() ? "Sí" : "No").append("\n");

        if (lastHealthCheckTime > 0) {
            stats.append("  Último check: ").append(getTimeSinceLastCheck()).append("ms ago\n");
        }
        if (lastHealthResponseTime > 0) {
            stats.append("  Última respuesta: ").append(getTimeSinceLastResponse()).append("ms ago\n");
        }

        return stats.toString();
    }

    /**
     * Resetea las estadísticas
     */
    public void resetStats() {
        totalChecksSent = 0;
        totalResponsesReceived = 0;
        totalTimeouts = 0;
        consecutiveFailures = 0;
        System.out.println("HealthChannel: Estadísticas reseteadas");
    }

    // ==================== MÉTODOS DE DIAGNÓSTICO ====================

    /**
     * Fuerza un health check inmediato
     */
    public void forceHealthCheck() {
        System.out.println("HealthChannel: Forzando health check");
        healthCheckPending.set(false); // Reset para permitir nuevo envío
        sendHealthCheck();
    }

    /**
     * Simula una respuesta de health check (para pruebas)
     */
    public void simulateResponse() {
        onHealthCheckResponse();
    }

    /**
     * Obtiene diagnóstico completo del estado de salud
     */
    public String getHealthDiagnosis() {
        if (!channel.isConnected()) {
            return "No conectado";
        }

        if (!peerResponding.get()) {
            return "Peer muerto - " + consecutiveFailures + " fallos";
        }

        if (healthCheckPending.get()) {
            long elapsed = System.currentTimeMillis() - lastHealthCheckTime;
            return "Esperando respuesta... (" + elapsed + "ms)";
        }

        if (lastHealthResponseTime > 0) {
            long elapsed = getTimeSinceLastResponse();
            return "Saludable - última respuesta hace " + elapsed + "ms";
        }

        return "Estado desconocido";
    }
}