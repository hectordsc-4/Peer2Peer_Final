package view;

import controller.Controller;
import model.Model;
import utils.NetworkUtils;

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
    private JRadioButton serverRadioButton;
    private JRadioButton clientRadioButton;
    private ButtonGroup roleGroup;
    private JTextField hostField;
    private JTextField portField;
    private JButton openPortButton;
    private JLabel localIPLabel;

    // Componentes existentes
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

    // Área de dibujo
    private BallDrawingPanel ballDrawingPanel;

    // Flag para controlar inicialización
    private boolean initialized = false;

    // Timer para animación
    private Timer animationTimer;

    // Constructor
    public View(Model model) {
        this.model = model;

        // Inicializar componentes de estado
        this.statusLabel = new JLabel("Estado: Listo");
        this.connectionStatusLabel = new JLabel("Conectado: No");
        this.peerStatusLabel = new JLabel("Peer: Inactivo");
        this.healthStatusLabel = new JLabel("Health: OK");
        this.roleLabel = new JLabel("Rol: No seleccionado");
        this.ballCountLabel = new JLabel("Pelotas: 0");

        System.out.println("View: Constructor - " + NetworkUtils.getLocalIP());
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

                    if (controller != null) {
                        controller.onViewReady();
                    }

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
        mainFrame = new JFrame("Peer-to-Peer Ball Game - " + NetworkUtils.getLocalIP());

        // Paneles
        gamePanel = new JPanel(new BorderLayout());
        controlPanel = new JPanel(new GridBagLayout());
        statusPanel = new JPanel(new GridLayout(1, 6, 5, 5));

        // === COMPONENTES PARA CONEXIÓN ENTRE DISPOSITIVOS ===
        serverRadioButton = new JRadioButton("Servidor", true);
        clientRadioButton = new JRadioButton("Cliente");
        roleGroup = new ButtonGroup();
        roleGroup.add(serverRadioButton);
        roleGroup.add(clientRadioButton);

        hostField = new JTextField(15);
        hostField.setText("192.168.1.");
        hostField.setEnabled(false); // Inicialmente deshabilitado (modo servidor por defecto)

        portField = new JTextField("8080", 5);

        openPortButton = new JButton("Abrir Puerto");
        openPortButton.setBackground(new Color(76, 175, 80));
        openPortButton.setForeground(Color.WHITE);
        openPortButton.setFont(new Font("Arial", Font.BOLD, 12));

        localIPLabel = new JLabel("IP Local: " + NetworkUtils.getLocalIP());
        localIPLabel.setForeground(Color.BLUE);

        // Componentes existentes
        disconnectButton = new JButton("Desconectar");
        disconnectButton.setEnabled(false);

        generateBallButton = new JButton("Generar Pelota");
        exitButton = new JButton("Salir");

        // Panel de dibujo
        ballDrawingPanel = new BallDrawingPanel(model);
        ballDrawingPanel.setPreferredSize(new Dimension(model.getWidth(), model.getHeight()));
        ballDrawingPanel.setBackground(Color.WHITE);
        ballDrawingPanel.setBorder(BorderFactory.createLineBorder(Color.BLACK));
    }

    private void layoutComponents() {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Fila 0: IP Local
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 3;
        controlPanel.add(localIPLabel, gbc);

        // Fila 1: Selector de rol
        gbc.gridy = 1;
        gbc.gridwidth = 1;
        controlPanel.add(new JLabel("Modo:"), gbc);
        gbc.gridx = 1;
        controlPanel.add(serverRadioButton, gbc);
        gbc.gridx = 2;
        controlPanel.add(clientRadioButton, gbc);

        // Fila 2: Host (solo para cliente)
        gbc.gridx = 0;
        gbc.gridy = 2;
        controlPanel.add(new JLabel("Host:"), gbc);
        gbc.gridx = 1;
        gbc.gridwidth = 2;
        controlPanel.add(hostField, gbc);

        // Fila 3: Puerto y botón
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 1;
        controlPanel.add(new JLabel("Puerto:"), gbc);
        gbc.gridx = 1;
        controlPanel.add(portField, gbc);
        gbc.gridx = 2;
        controlPanel.add(openPortButton, gbc);

        // Fila 4: Botones de acción
        gbc.gridx = 0;
        gbc.gridy = 4;
        controlPanel.add(disconnectButton, gbc);
        gbc.gridx = 1;
        controlPanel.add(generateBallButton, gbc);
        gbc.gridx = 2;
        controlPanel.add(exitButton, gbc);

        // Panel de estado
        statusPanel.add(roleLabel);
        statusPanel.add(connectionStatusLabel);
        statusPanel.add(peerStatusLabel);
        statusPanel.add(healthStatusLabel);
        statusPanel.add(ballCountLabel);
        statusPanel.add(statusLabel);

        // Bordes
        controlPanel.setBorder(BorderFactory.createTitledBorder("Control de Conexión"));
        statusPanel.setBorder(BorderFactory.createTitledBorder("Estado"));
        gamePanel.setBorder(BorderFactory.createTitledBorder("Área de Juego - IP: " +
                NetworkUtils.getLocalIP()));

        // Añadir paneles
        gamePanel.add(ballDrawingPanel, BorderLayout.CENTER);

        mainFrame.setLayout(new BorderLayout(10, 10));
        mainFrame.add(controlPanel, BorderLayout.NORTH);
        mainFrame.add(gamePanel, BorderLayout.CENTER);
        mainFrame.add(statusPanel, BorderLayout.SOUTH);
    }

    // ==================== MANEJADORES DE EVENTOS ====================

    private void setupEventHandlers() {
        // ===== MANEJADOR PARA BOTÓN SERVIDOR =====
        serverRadioButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                // Solo procesar si realmente está seleccionado
                if (!serverRadioButton.isSelected()) return;

                String currentRole = model.isServer() ? "Servidor" : "Cliente";
                System.out.println("\n🖱️ View: Usuario hizo clic en SERVIDOR (rol actual: " + currentRole + ")");

                // Si ya está en modo servidor, no hacer nada
                if (model.isServer()) {
                    System.out.println("   → Ya está en modo SERVIDOR, ignorando");
                    return;
                }

                // Verificar si hay pelotas que se perderán
                int ballCount = model.getBalls().size();
                if (ballCount > 0) {
                    int option = JOptionPane.showConfirmDialog(mainFrame,
                            "Al cambiar a modo SERVIDOR, las " + ballCount +
                                    " pelotas actuales se ELIMINARÁN.\n" +
                                    "¿Estás seguro?",
                            "Cambio a Modo Servidor",
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.WARNING_MESSAGE);

                    if (option != JOptionPane.YES_OPTION) {
                        // Cancelar: volver a seleccionar el rol anterior
                        System.out.println("   → Usuario CANCELÓ cambio a SERVIDOR");
                        clientRadioButton.setSelected(true);
                        return;
                    }
                }

                // Usuario confirmó: cambiar el rol
                System.out.println("   → Usuario CONFIRMÓ cambio a SERVIDOR");
                if (controller != null) {
                    try {
                        int port = Integer.parseInt(portField.getText().trim());
                        controller.startAsServer(port);
                    } catch (NumberFormatException ex) {
                        showErrorMessage("Puerto inválido");
                        clientRadioButton.setSelected(true);
                    }
                }
            }
        });

        // ===== MANEJADOR PARA BOTÓN CLIENTE =====
        clientRadioButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                // Solo procesar si realmente está seleccionado
                if (!clientRadioButton.isSelected()) return;

                String currentRole = model.isServer() ? "Servidor" : "Cliente";
                System.out.println("\n🖱️ View: Usuario hizo clic en CLIENTE (rol actual: " + currentRole + ")");

                // Si ya está en modo cliente, no hacer nada
                if (!model.isServer()) {
                    System.out.println("   → Ya está en modo CLIENTE, ignorando");
                    return;
                }

                // Verificar si hay pelotas que se perderán
                int ballCount = model.getBalls().size();
                if (ballCount > 0) {
                    int option = JOptionPane.showConfirmDialog(mainFrame,
                            "Al cambiar a modo CLIENTE, las " + ballCount +
                                    " pelotas actuales se ELIMINARÁN.\n" +
                                    "¿Estás seguro?",
                            "Cambio a Modo Cliente",
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.WARNING_MESSAGE);

                    if (option != JOptionPane.YES_OPTION) {
                        // Cancelar: volver a seleccionar el rol anterior
                        System.out.println("   → Usuario CANCELÓ cambio a CLIENTE");
                        serverRadioButton.setSelected(true);
                        return;
                    }
                }

                // Validar IP
                String host = hostField.getText().trim();
                if (host.isEmpty()) {
                    showErrorMessage("Debes introducir la IP del servidor");
                    serverRadioButton.setSelected(true);
                    return;
                }

                if (!isValidIP(host) && !host.equals("localhost")) {
                    showErrorMessage("IP no válida: " + host);
                    serverRadioButton.setSelected(true);
                    return;
                }

                // Usuario confirmó: cambiar el rol
                System.out.println("   → Usuario CONFIRMÓ cambio a CLIENTE");
                if (controller != null) {
                    try {
                        int port = Integer.parseInt(portField.getText().trim());
                        controller.connectToServer(host, port);
                    } catch (NumberFormatException ex) {
                        showErrorMessage("Puerto inválido");
                        serverRadioButton.setSelected(true);
                    }
                }
            }
        });

        // Botón Abrir Puerto / Conectar
        openPortButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                try {
                    int port = Integer.parseInt(portField.getText().trim());

                    if (port < 1 || port > 65535) {
                        showErrorMessage("Puerto inválido. Debe estar entre 1 y 65535.");
                        return;
                    }

                    if (serverRadioButton.isSelected()) {
                        // MODO SERVIDOR
                        if (!NetworkUtils.isPortAvailable(port)) {
                            int option = JOptionPane.showConfirmDialog(mainFrame,
                                    "El puerto " + port + " ya está en uso.\n" +
                                            "¿Quieres intentar con otro puerto?",
                                    "Puerto ocupado",
                                    JOptionPane.YES_NO_OPTION,
                                    JOptionPane.WARNING_MESSAGE);

                            if (option == JOptionPane.YES_OPTION) {
                                portField.setText(String.valueOf(port + 1));
                            }
                            return;
                        }

                        if (controller != null) {
                            controller.startAsServer(port);
                        }

                    } else {
                        // MODO CLIENTE
                        String host = hostField.getText().trim();

                        if (host.isEmpty()) {
                            showErrorMessage("Debes introducir la IP del servidor");
                            return;
                        }

                        if (!isValidIP(host) && !host.equals("localhost")) {
                            showErrorMessage("IP no válida: " + host);
                            return;
                        }

                        if (controller != null) {
                            controller.connectToServer(host, port);
                        }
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
                    controller.disconnectFromPeer();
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
    }

    /**
     * Valida formato de IP
     */
    private boolean isValidIP(String ip) {
        if (ip == null || ip.isEmpty()) return false;

        String[] parts = ip.split("\\.");
        if (parts.length != 4) return false;

        try {
            for (String part : parts) {
                int value = Integer.parseInt(part);
                if (value < 0 || value > 255) return false;
            }
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private void configureFrame() {
        mainFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        mainFrame.pack();
        mainFrame.setLocationRelativeTo(null);
        mainFrame.setVisible(true);
    }

    private void startAnimationTimer() {
        animationTimer = new Timer(16, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (ballDrawingPanel != null) {
                    ballDrawingPanel.repaint();
                }
            }
        });
        animationTimer.start();
    }

    // ==================== MÉTODOS DE ACTUALIZACIÓN ====================

    public void refreshBallDisplay() {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                if (ballDrawingPanel != null) {
                    ballDrawingPanel.repaint();
                    updateBallCount();
                }
            }
        });
    }

    public void showConnectionStatus(boolean connected) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                connectionStatusLabel.setText("Conectado: " + (connected ? "Sí" : "No"));
                openPortButton.setEnabled(!connected);
                disconnectButton.setEnabled(connected);
                serverRadioButton.setEnabled(!connected);
                clientRadioButton.setEnabled(!connected);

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

    /**
     * MÉTODO CRÍTICO: Actualiza la UI cuando el modelo cambia de rol
     * Garantiza que los radio buttons coincidan con el estado real del modelo
     */
    public void showRole(String role) {
        if (!initialized) return;

        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                System.out.println("\n🔴🔵 View: ACTUALIZANDO UI al rol: " + role);

                // 1. Actualizar label de texto
                roleLabel.setText("Rol: " + role);

                // 2. SINCRONIZAR radio buttons con el rol REAL del modelo
                if ("Servidor".equals(role)) {
                    // El modelo dice SERVIDOR
                    if (!serverRadioButton.isSelected()) {
                        System.out.println("   → Forzando selección de SERVIDOR en UI");
                        serverRadioButton.setSelected(true);
                    }
                    clientRadioButton.setSelected(false);
                    hostField.setEnabled(false);
                    openPortButton.setText("Abrir Puerto");
                    openPortButton.setBackground(new Color(76, 175, 80));
                    System.out.println("   → UI sincronizada a MODO SERVIDOR");

                } else if ("Cliente".equals(role)) {
                    // El modelo dice CLIENTE
                    if (!clientRadioButton.isSelected()) {
                        System.out.println("   → Forzando selección de CLIENTE en UI");
                        clientRadioButton.setSelected(true);
                    }
                    serverRadioButton.setSelected(false);
                    hostField.setEnabled(true);
                    openPortButton.setText("Conectar a Servidor");
                    openPortButton.setBackground(new Color(33, 150, 243));
                    System.out.println("   → UI sincronizada a MODO CLIENTE");
                }

                // 3. Actualizar texto informativo en el panel de juego
                ballDrawingPanel.repaint();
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

        private final Color DARK_RED = new Color(139, 0, 0);
        private final Color BALL_COLOR = new Color(255, 99, 71);
        private final Color SHADOW_COLOR = new Color(0, 0, 0, 50);
        private final Color HIGHLIGHT_COLOR = new Color(255, 255, 255, 100);

        public BallDrawingPanel(Model model) {
            this.model = model;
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

            // Dibujar cuadrícula
            g.setColor(new Color(240, 240, 240));
            for (int i = 0; i < getWidth(); i += 50) {
                g.drawLine(i, 0, i, getHeight());
            }
            for (int i = 0; i < getHeight(); i += 50) {
                g.drawLine(0, i, getWidth(), i);
            }

            // Dibujar línea divisoria y texto informativo
            Graphics2D g2d = (Graphics2D) g;
            g2d.setStroke(new BasicStroke(3));

            if (model.isServer()) {
                // 🔴 SERVIDOR: línea derecha - las pelotas SE VAN por aquí
                g.setColor(new Color(255, 0, 0, 180));
                g.drawLine(model.RIGHT_BORDER - 1, 0, model.RIGHT_BORDER - 1, getHeight());

                g.setFont(new Font("Arial", Font.BOLD, 14));
                g.setColor(Color.RED);
                g.drawString("🚪 SALIDA AL CLIENTE", model.RIGHT_BORDER - 180, 50);

                g.setFont(new Font("Arial", Font.PLAIN, 12));
                g.setColor(Color.BLUE);
                g.drawString("📥 ENTRADA DE CLIENTES", model.LEFT_BORDER + 10, 50);

            } else {
                // 🔵 CLIENTE: línea izquierda - las pelotas SE VAN por aquí
                g.setColor(new Color(0, 0, 255, 180));
                g.drawLine(model.LEFT_BORDER + 1, 0, model.LEFT_BORDER + 1, getHeight());

                g.setFont(new Font("Arial", Font.BOLD, 14));
                g.setColor(Color.BLUE);
                g.drawString("🚪 SALIDA AL SERVIDOR", model.LEFT_BORDER + 10, 50);

                g.setFont(new Font("Arial", Font.PLAIN, 12));
                g.setColor(Color.RED);
                g.drawString("📥 ENTRADA DE SERVIDORES", model.RIGHT_BORDER - 200, 50);
            }

            // Dibujar pelotas
            List<Model.Ball> balls = model.getBalls();

            if (balls.isEmpty()) {
                g.setColor(Color.GRAY);
                g.setFont(new Font("Arial", Font.ITALIC, 18));
                g.drawString("Haz clic en 'Generar Pelota'", 250, 300);
            } else {
                for (Model.Ball ball : balls) {
                    drawBall(g, ball);
                }
            }

            // Información en pantalla
            g.setColor(Color.BLACK);
            g.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g.drawString("IP Local: " + NetworkUtils.getLocalIP(), 10, 20);
            g.drawString("FPS: " + (frameTime > 0 ? 1000 / (int) frameTime : 0), 10, 35);
            g.drawString("Pelotas: " + balls.size(), 10, 50);

            if (!balls.isEmpty()) {
                Model.Ball firstBall = balls.get(0);
                g.drawString(String.format("Ball 0: (%d,%d) vel=(%d,%d)",
                        firstBall.getX(), firstBall.getY(),
                        firstBall.getSpeedX(), firstBall.getSpeedY()), 10, 65);
            }

            // Mostrar reglas activas
            g.setFont(new Font("Arial", Font.BOLD, 14));
            if (model.isServer()) {
                g.setColor(Color.RED);
                g.drawString("MODO SERVIDOR: Las pelotas SALEN por borde DERECHO", 200, 550);
            } else {
                g.setColor(Color.BLUE);
                g.drawString("MODO CLIENTE: Las pelotas SALEN por borde IZQUIERDO", 200, 550);
            }
        }

        private void drawBall(Graphics g, Model.Ball ball) {
            Graphics2D g2d = (Graphics2D) g.create();

            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Sombra
            g2d.setColor(SHADOW_COLOR);
            g2d.fillOval(ball.getX() + 2, ball.getY() + 2, ball.getSize(), ball.getSize());

            // Gradiente
            RadialGradientPaint gradient = new RadialGradientPaint(
                    ball.getX() + ball.getSize()/3,
                    ball.getY() + ball.getSize()/3,
                    ball.getSize()/2,
                    new float[]{0.0f, 1.0f},
                    new Color[]{BALL_COLOR, DARK_RED}
            );
            g2d.setPaint(gradient);
            g2d.fillOval(ball.getX(), ball.getY(), ball.getSize(), ball.getSize());

            // Borde
            g2d.setColor(Color.BLACK);
            g2d.setStroke(new BasicStroke(2));
            g2d.drawOval(ball.getX(), ball.getY(), ball.getSize(), ball.getSize());

            // Reflejo
            g2d.setColor(HIGHLIGHT_COLOR);
            g2d.fillOval(ball.getX() + ball.getSize()/5,
                    ball.getY() + ball.getSize()/5,
                    ball.getSize()/4,
                    ball.getSize()/4);

            g2d.dispose();
        }
    }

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
            }
        });
    }
}