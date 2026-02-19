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

        System.out.println("📡 Coms: CREADO");
    }

    // Método para establecer la referencia al Channel
    public void setChannel(Channel channel) {
        this.channel = channel;
        System.out.println("📡 Coms: Channel CONECTADO");
    }

    // ==================== MÉTODOS DE INICIO/PARADA ====================

    public void start() {
        if (!running) {
            running = true;
            startSenderThread();
            startReceiverThread();
            System.out.println("📡 Coms: Sistema de comunicaciones INICIADO");
        }
    }

    public void stop() {
        System.out.println("📡 Coms: Deteniendo comunicaciones...");
        running = false;

        if (senderThread != null) {
            senderThread.interrupt();
        }
        if (receiverThread != null) {
            receiverThread.interrupt();
        }

        outgoingQueue.clear();
        incomingQueue.clear();

        System.out.println("📡 Coms: Comunicaciones DETENIDAS");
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
        System.out.println("📡 Coms: Hilo de envío INICIADO");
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
        System.out.println("📡 Coms: Hilo de recepción INICIADO");
    }

    // ==================== PROCESAMIENTO DE MENSAJES SALIENTES ====================

    private void processOutgoingMessages() {
        System.out.println("📡 Coms: Hilo de envío EJECUTÁNDOSE");

        while (running) {
            try {
                // Tomar mensaje de la cola de salida (esperar hasta 100ms)
                byte[] message = outgoingQueue.poll(100, TimeUnit.MILLISECONDS);

                if (message != null) {
                    // Verificar que el channel existe y está conectado
                    if (channel != null && channel.isConnected()) {
                        System.out.println("📡 Coms: Enviando mensaje (" + message.length + " bytes)");

                        // Enviar mensaje a través del channel
                        boolean sent = channel.sendMessage(message);

                        if (sent) {
                            messagesSent++;
                            System.out.println("   ✅ Mensaje ENVIADO correctamente. Total enviados: " + messagesSent);
                        } else {
                            messagesFailed++;
                            System.err.println("   ❌ Error al ENVIAR mensaje. Fallos: " + messagesFailed);

                            // Reintentar o notificar fallo
                            handleSendFailure(message);
                        }
                    } else {
                        System.err.println("📡 Coms: Channel NO DISPONIBLE o desconectado - mensaje perdido");
                        messagesFailed++;
                    }
                }
            } catch (InterruptedException e) {
                System.out.println("📡 Coms: Hilo de envío INTERRUMPIDO");
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("📡 Coms: Error en hilo de envío: " + e.getMessage());
                e.printStackTrace();
            }
        }

        System.out.println("📡 Coms: Hilo de envío TERMINADO");
    }

    private void handleSendFailure(byte[] message) {
        // Opcional: Implementar lógica de reintento
        System.out.println("📡 Coms: Mensaje fallido - se podría reintentar");
    }

    // ==================== PROCESAMIENTO DE MENSAJES ENTRANTES ====================

    private void processIncomingMessages() {
        System.out.println("📡 Coms: Hilo de recepción EJECUTÁNDOSE");

        while (running) {
            try {
                if (channel != null && channel.isConnected()) {
                    // Recibir mensaje del channel (non-blocking)
                    byte[] message = channel.receiveMessage();

                    if (message != null) {
                        // Mensaje recibido
                        messagesReceived++;

                        System.out.println("\n📡 Coms: MENSAJE RECIBIDO (" + message.length + " bytes)");
                        System.out.println("   Total recibidos: " + messagesReceived);

                        // Mostrar cabecera para depuración
                        if (message.length > 0) {
                            int header = message[0];
                            String tipo = switch (header) {
                                case 0 -> "PELOTA";
                                case 1 -> "HEALTH QUESTION";
                                case 2 -> "HEALTH RESPONSE";
                                default -> "DESCONOCIDO";
                            };
                            System.out.println("   Tipo: " + tipo + " (cabecera " + header + ")");
                        }

                        // Procesar el mensaje inmediatamente
                        processReceivedMessage(message);
                    } else {
                        // Pequeña pausa si no hay mensajes
                        Thread.sleep(10);
                    }
                } else {
                    // Si no hay conexión, esperar un poco
                    Thread.sleep(100);
                }
            } catch (InterruptedException e) {
                System.out.println("📡 Coms: Hilo de recepción INTERRUMPIDO");
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.err.println("📡 Coms: Error en hilo de recepción: " + e.getMessage());
                e.printStackTrace();
            }
        }

        System.out.println("📡 Coms: Hilo de recepción TERMINADO");
    }

    private void processReceivedMessage(byte[] message) {
        // Verificar que el mensaje no sea nulo
        if (message == null || message.length == 0) {
            System.out.println("📡 Coms: Mensaje vacío ignorado");
            return;
        }

        // Verificar que MasterController existe
        if (masterController == null) {
            System.err.println("📡 Coms: MasterController es NULL - mensaje perdido");
            return;
        }

        // Notificar al MasterController
        System.out.println("📡 Coms: Entregando mensaje a MasterController");
        masterController.onMessageReceived(message);
    }

    // ==================== MÉTODOS PÚBLICOS PARA ENVÍO ====================

    /**
     * Envía un mensaje a través del sistema de comunicaciones
     * @param message Datos del mensaje a enviar
     * @return true si el mensaje se encoló correctamente
     */
    public boolean sendMessage(byte[] message) {
        if (message == null || message.length == 0) {
            System.err.println("📡 Coms: Intento de enviar mensaje VACÍO");
            return false;
        }

        if (!running) {
            System.err.println("📡 Coms: No se puede enviar mensaje - sistema DETENIDO");
            return false;
        }

        if (channel == null) {
            System.err.println("📡 Coms: No se puede enviar mensaje - channel NULL");
            messagesFailed++;
            return false;
        }

        if (!channel.isConnected()) {
            System.err.println("📡 Coms: No se puede enviar mensaje - channel DESCONECTADO");
            messagesFailed++;
            return false;
        }

        // Encolar mensaje para envío
        boolean queued = outgoingQueue.offer(message);

        if (queued) {
            System.out.println("📡 Coms: Mensaje ENCOLADO para envío. Tamaño: " + message.length + " bytes");
            System.out.println("   Cola actual: " + outgoingQueue.size() + " mensajes");
        } else {
            System.err.println("📡 Coms: Error al ENCOLAR mensaje (cola llena)");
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
        try {
            System.out.println("📡 Coms: Enviando mensaje PRIORITARIO");
            boolean sent = channel.sendMessage(message);

            if (sent) {
                messagesSent++;
                System.out.println("   ✅ Mensaje prioritario ENVIADO");
            } else {
                messagesFailed++;
                System.err.println("   ❌ Error al enviar mensaje prioritario");
            }
            return sent;
        } catch (Exception e) {
            System.err.println("📡 Coms: Excepción en envío prioritario: " + e.getMessage());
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
        return String.format("📊 Coms Stats - Enviados: %d, Recibidos: %d, Fallos: %d, Cola: %d",
                messagesSent, messagesReceived, messagesFailed, outgoingQueue.size());
    }

    // ==================== MÉTODOS PARA GESTIÓN DE CONEXIÓN ====================

    /**
     * Notifica que la conexión se ha perdido
     */
    public void onConnectionLost() {
        System.out.println("📡 Coms: ⚠️ CONEXIÓN PERDIDA");

        // Vaciar colas
        outgoingQueue.clear();
        System.out.println("📡 Coms: Colas vaciadas");

        // Notificar al MasterController
        if (masterController != null) {
            masterController.onConnectionLost();
        }
    }

    /**
     * Notifica que se ha establecido una nueva conexión
     */
    public void onConnectionEstablished() {
        System.out.println("\n📡 Coms: ✅ CONEXIÓN ESTABLECIDA");

        // Reiniciar estadísticas de fallos
        messagesFailed = 0;

        // Asegurar que el sistema está corriendo
        if (!running) {
            start();
        }

        System.out.println("📡 Coms: Listo para enviar/recibir mensajes");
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