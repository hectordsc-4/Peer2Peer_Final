package coms;

import mastercontroller.MasterController;
import channel.Channel;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class Coms {

    private MasterController masterController;
    private Channel channel;

    // Colas para manejo de mensajes (thread-safe)
    private BlockingQueue<byte[]> outgoingQueue;
    private BlockingQueue<byte[]> incomingQueue;

    // Hilos para procesamiento de mensajes
    private Thread senderThread;
    private Thread receiverThread;
    private boolean running;

    // Estadísticas de comunicación
    private int messagesSent;
    private int messagesReceived;
    private int messagesFailed;

    public Coms(MasterController masterController) {
        this.masterController = masterController;
        this.outgoingQueue = new LinkedBlockingQueue<>();
        this.incomingQueue = new LinkedBlockingQueue<>();
        this.running = false;
        this.messagesSent = 0;
        this.messagesReceived = 0;
        this.messagesFailed = 0;
    }

    // Método para establecer la referencia al Channel (inyección de dependencia)
    public void setChannel(Channel channel) {
        this.channel = channel;
    }

    // ==================== MÉTODOS DE INICIO/PARADA ====================

    public void start() {
        if (!running) {
            running = true;
            startSenderThread();
            startReceiverThread();
            System.out.println("Coms: Sistema de comunicaciones iniciado");
        }
    }

    public void stop() {
        running = false;

        // Interrumpir hilos
        if (senderThread != null) {
            senderThread.interrupt();
        }
        if (receiverThread != null) {
            receiverThread.interrupt();
        }

        // Vaciar colas
        outgoingQueue.clear();
        incomingQueue.clear();

        System.out.println("Coms: Sistema de comunicaciones detenido");
    }

    private void startSenderThread() {
        senderThread = new Thread(new Runnable() {
            @Override
            public void run() {
                processOutgoingMessages();
            }
        }, "Coms-Sender");
        senderThread.setDaemon(true);
        senderThread.start();
    }

    private void startReceiverThread() {
        receiverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                processIncomingMessages();
            }
        }, "Coms-Receiver");
        receiverThread.setDaemon(true);
        receiverThread.start();
    }

    // ==================== PROCESAMIENTO DE MENSAJES SALIENTES ====================

    private void processOutgoingMessages() {
        while (running) {
            try {
                // Tomar mensaje de la cola de salida (esperar hasta 1 segundo)
                byte[] message = outgoingQueue.poll(1000, TimeUnit.MILLISECONDS);

                if (message != null && channel != null && channel.isConnected()) {
                    // Enviar mensaje a través del channel
                    boolean sent = channel.sendMessage(message);

                    if (sent) {
                        messagesSent++;
                        System.out.println("Coms: Mensaje enviado correctamente. Total: " + messagesSent);
                    } else {
                        messagesFailed++;
                        System.out.println("Coms: Error al enviar mensaje. Fallos: " + messagesFailed);

                        // Reintentar o notificar fallo
                        handleSendFailure(message);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void handleSendFailure(byte[] message) {
        // Aquí se podría implementar lógica de reintento
        // Por ahora, notificamos al MasterController
        if (masterController != null) {
            // Podríamos crear un método específico para notificar fallos de envío
            // masterController.onSendFailure(message);
        }
    }

    // ==================== PROCESAMIENTO DE MENSAJES ENTRANTES ====================

    private void processIncomingMessages() {
        while (running) {
            try {
                if (channel != null && channel.isConnected()) {
                    // Recibir mensaje del channel (non-blocking)
                    byte[] message = channel.receiveMessage();

                    if (message != null) {
                        // Poner en cola de entrada para procesamiento
                        incomingQueue.offer(message);
                        messagesReceived++;

                        // Procesar inmediatamente (o podríamos tener otro hilo para procesamiento)
                        processReceivedMessage(message);

                        System.out.println("Coms: Mensaje recibido. Total: " + messagesReceived);
                    } else {
                        // Pequeña pausa si no hay mensajes
                        Thread.sleep(10);
                    }
                } else {
                    // Si no hay conexión, esperar un poco
                    Thread.sleep(100);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void processReceivedMessage(byte[] message) {
        // Verificar que el mensaje no sea nulo y tenga al menos la cabecera
        if (message == null || message.length == 0) {
            System.out.println("Coms: Mensaje recibido vacío");
            return;
        }

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onMessageReceived(message);
        }

        // Log del tipo de mensaje según cabecera
        int header = message[0];
        switch (header) {
            case 0:
                System.out.println("Coms: Mensaje tipo BOLA recibido, tamaño: " + message.length);
                break;
            case 1:
                System.out.println("Coms: Mensaje tipo HEALTH_CHECK_PREGUNTA recibido");
                break;
            case 2:
                System.out.println("Coms: Mensaje tipo HEALTH_CHECK_RESPUESTA recibido");
                break;
            default:
                System.out.println("Coms: Mensaje tipo DESCONOCIDO recibido, cabecera: " + header);
        }
    }

    // ==================== MÉTODOS PÚBLICOS PARA ENVÍO ====================

    /**
     * Envía un mensaje a través del sistema de comunicaciones
     * @param message Datos del mensaje a enviar
     * @return true si el mensaje se encoló correctamente
     */
    public boolean sendMessage(byte[] message) {
        if (message == null || message.length == 0) {
            System.out.println("Coms: Intento de enviar mensaje vacío");
            return false;
        }

        if (!running) {
            System.out.println("Coms: No se puede enviar mensaje, sistema detenido");
            return false;
        }

        if (channel == null || !channel.isConnected()) {
            System.out.println("Coms: No se puede enviar mensaje, canal no conectado");
            messagesFailed++;
            return false;
        }

        // Encolar mensaje para envío
        boolean queued = outgoingQueue.offer(message);

        if (queued) {
            System.out.println("Coms: Mensaje encolado para envío. Tamaño: " + message.length + " bytes");
        } else {
            System.out.println("Coms: Error al encolar mensaje (cola llena)");
            messagesFailed++;
        }

        return queued;
    }

    /**
     * Envía un mensaje de alta prioridad (salta la cola)
     */
    public boolean sendPriorityMessage(byte[] message) {
        if (message == null || message.length == 0) {
            return false;
        }

        if (!running || channel == null || !channel.isConnected()) {
            return false;
        }

        // Para mensajes prioritarios, intentamos enviar directamente
        // sin pasar por la cola (útil para health checks)
        try {
            boolean sent = channel.sendMessage(message);
            if (sent) {
                messagesSent++;
                System.out.println("Coms: Mensaje prioritario enviado");
            } else {
                messagesFailed++;
                System.out.println("Coms: Error al enviar mensaje prioritario");
            }
            return sent;
        } catch (Exception e) {
            System.out.println("Coms: Excepción en envío prioritario: " + e.getMessage());
            messagesFailed++;
            return false;
        }
    }

    // ==================== MÉTODOS DE ESTADO ====================

    public boolean isRunning() {
        return running;
    }

    public int getQueueSize() {
        return outgoingQueue.size();
    }

    public int getMessagesSent() {
        return messagesSent;
    }

    public int getMessagesReceived() {
        return messagesReceived;
    }

    public int getMessagesFailed() {
        return messagesFailed;
    }

    public String getStats() {
        return String.format("Coms Stats - Enviados: %d, Recibidos: %d, Fallos: %d, Cola: %d",
                messagesSent, messagesReceived, messagesFailed, outgoingQueue.size());
    }

    // ==================== MÉTODOS PARA GESTIÓN DE CONEXIÓN ====================

    /**
     * Notifica que la conexión se ha perdido
     */
    public void onConnectionLost() {
        System.out.println("Coms: Notificada pérdida de conexión");

        // Vaciar colas
        outgoingQueue.clear();

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onConnectionLost();
        }
    }

    /**
     * Notifica que se ha establecido una nueva conexión
     */
    public void onConnectionEstablished() {
        System.out.println("Coms: Conexión establecida");

        // Reiniciar estadísticas
        messagesFailed = 0;

        // Asegurar que el sistema está corriendo
        if (!running) {
            start();
        }
    }

    // ==================== MÉTODOS DE UTILIDAD ====================

    /**
     * Crea un mensaje con la cabecera especificada
     */
    public static byte[] createMessage(byte header) {
        return new byte[]{header};
    }

    /**
     * Crea un mensaje con cabecera y datos
     */
    public static byte[] createMessage(byte header, byte[] data) {
        byte[] message = new byte[1 + (data != null ? data.length : 0)];
        message[0] = header;

        if (data != null && data.length > 0) {
            System.arraycopy(data, 0, message, 1, data.length);
        }

        return message;
    }

    /**
     * Extrae la cabecera de un mensaje
     */
    public static byte getHeader(byte[] message) {
        if (message == null || message.length == 0) {
            return -1;
        }
        return message[0];
    }

    /**
     * Extrae los datos de un mensaje (sin cabecera)
     */
    public static byte[] getData(byte[] message) {
        if (message == null || message.length <= 1) {
            return new byte[0];
        }

        byte[] data = new byte[message.length - 1];
        System.arraycopy(message, 1, data, 0, data.length);
        return data;
    }
}
