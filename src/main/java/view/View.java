package view;

import controller.Controller;
import model.Model;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;

public class View {

    private Controller controller;
    private Model model;

    // Componentes principales de la UI
    private JFrame mainFrame;
    private JPanel gamePanel;
    private JPanel controlPanel;
    private JPanel statusPanel;

    // Componentes de control
    private JTextField hostField;
    private JTextField portField;
    private JButton connectButton;
    private JButton disconnectButton;
    private JButton generateBallButton;
    private JButton exitButton;

    // Componentes de estado
    private JLabel statusLabel;
    private JLabel connectionStatusLabel;
    private JLabel peerStatusLabel;
    private JLabel healthStatusLabel;
    private JLabel roleLabel;
    private JLabel ballCountLabel;

    // Área de dibujo para las pelotas
    private BallDrawingPanel ballDrawingPanel;

    // Flag para controlar inicialización
    private boolean initialized = false;

    // Timer para animación (independiente del gameLoop)
    private Timer animationTimer;

    // Constructor
    public View(Model model) {
        this.model = model;

        // Inicializar componentes de estado aquí para evitar null
        this.statusLabel = new JLabel("Estado: Listo");
        this.connectionStatusLabel = new JLabel("Conectado: No");
        this.peerStatusLabel = new JLabel("Peer: Inactivo");
        this.healthStatusLabel = new JLabel("Health: OK");
        this.roleLabel = new JLabel("Rol: " + (model.isServer() ? "Servidor" : "Cliente"));
        this.ballCountLabel = new JLabel("Pelotas: 0");

        System.out.println("View: Constructor - Rol inicial: " + roleLabel.getText());
    }

    // Método para establecer el controller
    public void setController(Controller controller) {
        this.controller = controller;
    }

    // ==================== MÉTODOS DE INICIALIZACIÓN ====================

    public void createAndShowGUI() {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                try {
                    initializeComponents();
                    layoutComponents();
                    setupEventHandlers();
                    configureFrame();

                    initialized = true;
                    System.out.println("View: GUI inicializada correctamente");

                    // Notificar al controller
                    if (controller != null) {
                        controller.onViewReady();
                    }

                    // Iniciar timer de animación (30 FPS)
                    startAnimationTimer();

                } catch (Exception e) {
                    System.err.println("View: Error al crear GUI: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        });
    }

    private void initializeComponents() {
        // Frame principal
        mainFrame = new JFrame("Peer-to-Peer Ball Game");

        // Paneles
        gamePanel = new JPanel(new BorderLayout());
        controlPanel = new JPanel(new GridBagLayout());
        statusPanel = new JPanel(new GridLayout(1, 6, 5, 5));

        // Campo de texto para host y puerto
        hostField = new JTextField("localhost", 15);
        portField = new JTextField("8080", 5);

        // Botones
        connectButton = new JButton("Conectar");
        disconnectButton = new JButton("Desconectar");
        generateBallButton = new JButton("Generar Pelota");
        exitButton = new JButton("Salir");

        // Panel de dibujo
        ballDrawingPanel = new BallDrawingPanel(model);
        ballDrawingPanel.setPreferredSize(new Dimension(model.getWidth(), model.getHeight()));
        ballDrawingPanel.setBackground(Color.WHITE);
        ballDrawingPanel.setBorder(BorderFactory.createLineBorder(Color.BLACK));

        // Estado inicial de botones
        disconnectButton.setEnabled(false);

        System.out.println("View: Componentes inicializados");
    }

    private void layoutComponents() {
        // Configurar panel de control con GridBagLayout
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Fila 0: Label Host
        gbc.gridx = 0;
        gbc.gridy = 0;
        controlPanel.add(new JLabel("Host:"), gbc);

        // Fila 0: Campo Host
        gbc.gridx = 1;
        gbc.gridwidth = 2;
        controlPanel.add(hostField, gbc);

        // Fila 0: Label Puerto
        gbc.gridx = 3;
        gbc.gridwidth = 1;
        controlPanel.add(new JLabel("Puerto:"), gbc);

        // Fila 0: Campo Puerto
        gbc.gridx = 4;
        controlPanel.add(portField, gbc);

        // Fila 1: Botón Conectar
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 2;
        controlPanel.add(connectButton, gbc);

        // Fila 1: Botón Desconectar
        gbc.gridx = 2;
        gbc.gridwidth = 2;
        controlPanel.add(disconnectButton, gbc);

        // Fila 2: Botón Generar Pelota
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 3;
        controlPanel.add(generateBallButton, gbc);

        // Fila 2: Botón Salir
        gbc.gridx = 3;
        gbc.gridwidth = 2;
        controlPanel.add(exitButton, gbc);

        // Configurar panel de estado
        statusPanel.add(roleLabel);
        statusPanel.add(connectionStatusLabel);
        statusPanel.add(peerStatusLabel);
        statusPanel.add(healthStatusLabel);
        statusPanel.add(ballCountLabel);
        statusPanel.add(statusLabel);

        // Establecer bordes para los paneles
        controlPanel.setBorder(BorderFactory.createTitledBorder("Control"));
        statusPanel.setBorder(BorderFactory.createTitledBorder("Estado"));
        gamePanel.setBorder(BorderFactory.createTitledBorder("Área de Juego"));

        // Añadir paneles al gamePanel
        gamePanel.add(ballDrawingPanel, BorderLayout.CENTER);

        // Configurar layout del frame principal
        mainFrame.setLayout(new BorderLayout(10, 10));
        mainFrame.add(controlPanel, BorderLayout.NORTH);
        mainFrame.add(gamePanel, BorderLayout.CENTER);
        mainFrame.add(statusPanel, BorderLayout.SOUTH);

        System.out.println("View: Layout completado");
    }

    private void setupEventHandlers() {
        // Botón Conectar
        connectButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                String host = hostField.getText().trim();
                int port;
                try {
                    port = Integer.parseInt(portField.getText().trim());
                    if (port < 1 || port > 65535) {
                        showErrorMessage("Puerto inválido. Debe estar entre 1 y 65535.");
                        return;
                    }
                    if (controller != null) {
                        controller.onConnectButtonClicked(host, port);
                    }
                } catch (NumberFormatException ex) {
                    showErrorMessage("Puerto debe ser un número válido.");
                }
            }
        });

        // Botón Desconectar
        disconnectButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (controller != null) {
                    controller.onDisconnectButtonClicked();
                }
            }
        });

        // Botón Generar Pelota
        generateBallButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (controller != null) {
                    controller.onGenerateBallButtonClicked();
                }
            }
        });

        // Botón Salir
        exitButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (controller != null) {
                    controller.onExitButtonClicked();
                }
            }
        });

        System.out.println("View: Event handlers configurados");
    }

    private void configureFrame() {
        mainFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        mainFrame.pack();
        mainFrame.setLocationRelativeTo(null); // Centrar en pantalla
        mainFrame.setVisible(true);

        System.out.println("View: Frame configurado y visible");
    }

    /**
     * Timer de animación que repinta constantemente (30 FPS)
     * ESTE ES EL CORAZÓN DE LA ANIMACIÓN
     */
    private void startAnimationTimer() {
        animationTimer = new Timer(16, new ActionListener() { // ~60 FPS (16ms)
            private int frameCount = 0;
            private long lastTime = System.currentTimeMillis();

            @Override
            public void actionPerformed(ActionEvent e) {
                frameCount++;
                long currentTime = System.currentTimeMillis();

                if (ballDrawingPanel != null) {
                    // Repintar el panel en cada frame
                    ballDrawingPanel.repaint();

                    // Calcular FPS cada 30 frames
                    if (frameCount % 30 == 0) {
                        long elapsed = currentTime - lastTime;
                        int fps = (int) (30000 / elapsed); // 30 frames * 1000 / tiempo
                        System.out.println("View: Animación - Frame " + frameCount +
                                " | FPS: " + fps +
                                " | Pelotas: " + model.getBalls().size());
                        lastTime = currentTime;
                    }
                }
            }
        });
        animationTimer.start();
        System.out.println("View: 🎬 Timer de animación iniciado (60 FPS)");
    }

    // ==================== MÉTODOS DE ACTUALIZACIÓN ====================

    public void refreshBallDisplay() {
        if (!initialized) {
            return;
        }

        // Forzar repintado inmediato
        if (ballDrawingPanel != null) {
            ballDrawingPanel.repaint();
            updateBallCount();
        }
    }

    public void showConnectionStatus(boolean connected) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                connectionStatusLabel.setText("Conectado: " + (connected ? "Sí" : "No"));
                connectButton.setEnabled(!connected);
                disconnectButton.setEnabled(connected);

                if (connected) {
                    statusLabel.setText("Estado: Conectado");
                } else {
                    statusLabel.setText("Estado: Desconectado");
                }
            }
        });
    }

    public void showPeerStatus(boolean alive) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                peerStatusLabel.setText("Peer: " + (alive ? "Activo" : "Inactivo"));
            }
        });
    }

    public void showHealthCheckStatus(String status) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                healthStatusLabel.setText("Health: " + status);
            }
        });
    }

    public void showRole(String role) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                if (roleLabel != null) {
                    roleLabel.setText("Rol: " + role);
                }
            }
        });
    }

    private void updateBallCount() {
        if (!initialized) return;

        int count = model.getBalls().size();
        ballCountLabel.setText("Pelotas: " + count);
    }

    public void showMessage(final String message) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                statusLabel.setText("Estado: " + message);
            }
        });
    }

    public void showConnectionError(final String error) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                JOptionPane.showMessageDialog(mainFrame,
                        "Error de conexión: " + error,
                        "Error",
                        JOptionPane.ERROR_MESSAGE);
                statusLabel.setText("Estado: Error de conexión");
            }
        });
    }

    private void showErrorMessage(final String message) {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                JOptionPane.showMessageDialog(mainFrame,
                        message,
                        "Error",
                        JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    // ==================== PANEL DE DIBUJO ====================

    private class BallDrawingPanel extends JPanel {

        private Model model;
        private long lastFrameTime = System.currentTimeMillis();
        private int frameCount = 0;

        // Colores personalizados
        private final Color DARK_RED = new Color(139, 0, 0);
        private final Color BALL_COLOR = new Color(255, 99, 71); // Tomato
        private final Color SHADOW_COLOR = new Color(0, 0, 0, 50);
        private final Color HIGHLIGHT_COLOR = new Color(255, 255, 255, 100);

        public BallDrawingPanel(Model model) {
            this.model = model;
            System.out.println("View: BallDrawingPanel creado");
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);

            frameCount++;
            long currentTime = System.currentTimeMillis();
            long frameTime = currentTime - lastFrameTime;
            lastFrameTime = currentTime;

            // Dibujar fondo
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, getWidth(), getHeight());

            // Dibujar cuadrícula de fondo (opcional, para ver movimiento)
            g.setColor(new Color(240, 240, 240));
            for (int i = 0; i < getWidth(); i += 50) {
                g.drawLine(i, 0, i, getHeight());
            }
            for (int i = 0; i < getHeight(); i += 50) {
                g.drawLine(0, i, getWidth(), i);
            }

            // Dibujar línea divisoria
            Graphics2D g2d = (Graphics2D) g;
            g2d.setStroke(new BasicStroke(2));

            if (model.isServer()) {
                // Servidor: línea derecha
                g.setColor(Color.BLUE);
                g.drawLine(model.RIGHT_BORDER - 1, 0, model.RIGHT_BORDER - 1, getHeight());
                g.setFont(new Font("Arial", Font.BOLD, 12));
                g.drawString("LÍMITE DE TRANSFERENCIA (al cliente)", model.RIGHT_BORDER - 220, 30);
            } else {
                // Cliente: línea izquierda
                g.setColor(Color.RED);
                g.drawLine(model.LEFT_BORDER + 1, 0, model.LEFT_BORDER + 1, getHeight());
                g.setFont(new Font("Arial", Font.BOLD, 12));
                g.drawString("LÍMITE DE TRANSFERENCIA (al servidor)", model.LEFT_BORDER + 10, 30);
            }

            // Dibujar todas las pelotas
            List<Model.Ball> balls = model.getBalls();

            if (balls.isEmpty()) {
                // Mostrar mensaje si no hay pelotas
                g.setColor(Color.GRAY);
                g.setFont(new Font("Arial", Font.ITALIC, 18));
                g.drawString("Haz clic en 'Generar Pelota' para comenzar", 200, 300);
            } else {
                for (Model.Ball ball : balls) {
                    drawBall(g, ball);
                }
            }

            // Mostrar información de depuración
            g.setColor(Color.BLACK);
            g.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g.drawString("Frames: " + frameCount + " | Frame time: " + frameTime + "ms", 10, 20);
            g.drawString("Pelotas: " + balls.size(), 10, 40);

            // Mostrar posición de la primera pelota si existe
            if (!balls.isEmpty()) {
                Model.Ball firstBall = balls.get(0);
                g.drawString(String.format("Ball 0: (%d,%d) vel=(%d,%d)",
                        firstBall.getX(), firstBall.getY(),
                        firstBall.getSpeedX(), firstBall.getSpeedY()), 10, 60);
            }

            // Mostrar FPS
            int fps = frameTime > 0 ? 1000 / (int) frameTime : 0;
            g.setColor(Color.BLUE);
            g.setFont(new Font("Arial", Font.BOLD, 14));
            g.drawString("FPS: " + fps, getWidth() - 100, 30);
        }

        private void drawBall(Graphics g, Model.Ball ball) {
            Graphics2D g2d = (Graphics2D) g.create();

            // Habilitar antialiasing
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            // Dibujar sombra
            g2d.setColor(SHADOW_COLOR);
            g2d.fillOval(ball.getX() + 2, ball.getY() + 2, ball.getSize(), ball.getSize());

            // Dibujar pelota con gradiente
            RadialGradientPaint gradient = new RadialGradientPaint(
                    ball.getX() + ball.getSize()/3,
                    ball.getY() + ball.getSize()/3,
                    ball.getSize()/2,
                    new float[]{0.0f, 1.0f},
                    new Color[]{BALL_COLOR, DARK_RED}
            );
            g2d.setPaint(gradient);
            g2d.fillOval(ball.getX(), ball.getY(), ball.getSize(), ball.getSize());

            // Dibujar borde
            g2d.setColor(Color.BLACK);
            g2d.setStroke(new BasicStroke(2));
            g2d.drawOval(ball.getX(), ball.getY(), ball.getSize(), ball.getSize());

            // Dibujar reflejo
            g2d.setColor(HIGHLIGHT_COLOR);
            g2d.fillOval(ball.getX() + ball.getSize()/5,
                    ball.getY() + ball.getSize()/5,
                    ball.getSize()/4,
                    ball.getSize()/4);

            // Dibujar número de pelota para identificación
            g2d.setColor(Color.WHITE);
            g2d.setFont(new Font("Arial", Font.BOLD, 10));
            String id = String.valueOf(System.identityHashCode(ball) % 100);
            g2d.drawString(id, ball.getX() + ball.getSize()/2 - 5,
                    ball.getY() + ball.getSize()/2 + 5);

            g2d.dispose();
        }
    }

    // ==================== MÉTODOS DE CIERRE ====================

    public void close() {
        if (animationTimer != null) {
            animationTimer.stop();
        }

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                if (mainFrame != null) {
                    mainFrame.dispose();
                }
                System.out.println("View: Cerrada");
            }
        });
    }
}