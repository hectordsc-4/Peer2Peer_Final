package org.example;

import mastercontroller.MasterController;

public class Main {

    // Constantes para los argumentos
    private static final String SERVER_ARG_LONG = "--server";
    private static final String SERVER_ARG_SHORT = "-s";
    private static final String CLIENT_ARG_LONG = "--client";
    private static final String CLIENT_ARG_SHORT = "-c";
    private static final String HELP_ARG_LONG = "--help";
    private static final String HELP_ARG_SHORT = "-h";
    private static final String CONNECT_ARG_LONG = "--connect";
    private static final String CONNECT_ARG_SHORT = "-conn";
    private static final String HOST_ARG_LONG = "--host";
    private static final String PORT_ARG_LONG = "--port";
    private static final String DEBUG_ARG = "--debug";
    private static final String TEST_ARG = "--test";

    // Colores para la consola
    private static final String ANSI_RESET = "\u001B[0m";
    private static final String ANSI_GREEN = "\u001B[32m";
    private static final String ANSI_YELLOW = "\u001B[33m";
    private static final String ANSI_CYAN = "\u001B[36m";
    private static final String ANSI_RED = "\u001B[31m";
    private static final String ANSI_PURPLE = "\u001B[35m";
    private static final String ANSI_BLUE = "\u001B[34m";

    // Modos
    private static boolean debugMode = false;
    private static boolean testMode = false;

    public static void main(String[] args) {
        try {
            // Mostrar banner de inicio
            printBanner();

            // Procesar argumentos de línea de comandos
            CommandLineOptions options = parseArguments(args);

            // Activar modos especiales
            debugMode = options.debug;
            testMode = options.test;

            // Mostrar ayuda si es necesario
            if (options.showHelp) {
                printHelp();
                System.exit(0);
            }

            // Mostrar configuración seleccionada
            printConfiguration(options);

            // Crear el MasterController
            System.out.println(ANSI_GREEN + "\n🚀 CREANDO MASTERCONTROLLER..." + ANSI_RESET);
            MasterController masterController = new MasterController();

            // Iniciar la aplicación en el modo correspondiente
            System.out.println(ANSI_PURPLE + "📡 INICIANDO APLICACIÓN en modo: " +
                    (options.asServer ? "SERVIDOR" : "CLIENTE") + ANSI_RESET);
            masterController.startApplication(options.asServer);

            // Si es modo prueba, generar pelotas automáticamente después de un momento
            if (testMode) {
                startTestMode(masterController);
            }

            // SI ES CLIENTE Y SE ESPECIFICÓ CONEXIÓN AUTOMÁTICA
            // ¡ESTA ES LA PARTE CRÍTICA PARA CONECTAR LAS INSTANCIAS!
            if (!options.asServer && options.autoConnect) {
                // Esperar a que la UI se inicialice completamente
                System.out.println(ANSI_YELLOW + "\n⏳ Esperando 2 segundos para que la UI se inicialice..." + ANSI_RESET);
                Thread.sleep(2000);

                System.out.println(ANSI_BLUE + "\n🔌🔌🔌 CONECTANDO AUTOMÁTICAMENTE 🔌🔌🔌" + ANSI_RESET);
                System.out.println(ANSI_BLUE + "   Servidor: " + options.serverHost + ":" + options.serverPort + ANSI_RESET);

                // Verificar que el controller existe
                if (masterController.getController() != null) {
                    System.out.println(ANSI_GREEN + "   ✅ Controller encontrado" + ANSI_RESET);

                    // ¡ESTA ES LA LÍNEA MÁS IMPORTANTE!
                    // Llama al método connectToPeer del Controller
                    masterController.getController().connectToPeer(
                            options.serverHost,
                            options.serverPort
                    );

                    System.out.println(ANSI_GREEN + "   ✅ Conexión automática INICIADA" + ANSI_RESET);
                    System.out.println(ANSI_GREEN + "   📍 Revisa la consola para ver el progreso de la conexión" + ANSI_RESET);
                } else {
                    System.err.println(ANSI_RED + "❌ ERROR: Controller no disponible" + ANSI_RESET);
                    System.err.println(ANSI_RED + "   La aplicación no podrá conectarse automáticamente" + ANSI_RESET);
                }
            }

            // Mostrar instrucciones según el modo
            printInstructions(options);

            // Si es servidor, mostrar información adicional
            if (options.asServer) {
                System.out.println(ANSI_CYAN + "\n🌐 SERVIDOR ESPERANDO CONEXIONES en puerto " + options.serverPort + ANSI_RESET);
                System.out.println(ANSI_CYAN + "   Para conectar un cliente, ejecuta:" + ANSI_RESET);
                System.out.println(ANSI_YELLOW + "   java -jar p2pball.jar --connect localhost:" + options.serverPort + ANSI_RESET);
            }

            System.out.println(ANSI_GREEN + "\n✅✅✅ APLICACIÓN INICIADA CORRECTAMENTE ✅✅✅" + ANSI_RESET);
            System.out.println(ANSI_YELLOW + "🔍 Revisa la consola para ver los mensajes de depuración" + ANSI_RESET);

        } catch (Exception e) {
            System.err.println(ANSI_RED + "\n❌ ERROR FATAL al iniciar la aplicación:" + ANSI_RESET);
            System.err.println("   " + e.getMessage());
            if (debugMode) {
                e.printStackTrace();
            } else {
                System.err.println("   Usa --debug para ver el stack trace completo");
            }
            System.exit(1);
        }
    }

    /**
     * Inicia el modo de prueba generando pelotas automáticamente
     */
    private static void startTestMode(MasterController masterController) {
        System.out.println(ANSI_PURPLE + "\n🧪🧪🧪 MODO PRUEBA ACTIVADO 🧪🧪🧪" + ANSI_RESET);

        // Crear un hilo para generar pelotas automáticamente
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // Esperar a que la GUI se inicialice
                    System.out.println(ANSI_PURPLE + "🧪 Esperando 2 segundos antes de generar pelotas..." + ANSI_RESET);
                    Thread.sleep(2000);

                    for (int i = 1; i <= 3; i++) {
                        System.out.println(ANSI_PURPLE + "🧪 Generando pelota de prueba #" + i + ANSI_RESET);

                        if (masterController.getController() != null) {
                            masterController.getController().generateNewBall();
                        }

                        Thread.sleep(1000);
                    }

                    System.out.println(ANSI_PURPLE + "\n🧪✅ 3 pelotas de prueba generadas" + ANSI_RESET);
                    System.out.println(ANSI_PURPLE + "🧪 Las pelotas DEBERÍAN estar moviéndose ahora" + ANSI_RESET);
                    System.out.println(ANSI_PURPLE + "🧪 Revisa la ventana para ver el movimiento" + ANSI_RESET);

                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            }
        }).start();
    }

    /**
     * Muestra el banner de inicio
     */
    private static void printBanner() {
        System.out.println(ANSI_CYAN);
        System.out.println("╔══════════════════════════════════════════════════════════╗");
        System.out.println("║                                                          ║");
        System.out.println("║     🎮 PEER-TO-PEER BALL GAME - VERSIÓN 1.0             ║");
        System.out.println("║                                                          ║");
        System.out.println("║     Una aplicación P2P con pelotas que viajan           ║");
        System.out.println("║     entre instancias mediante comunicación TCP          ║");
        System.out.println("║                                                          ║");
        System.out.println("║     🏀 LAS PELOTAS DEBEN MOVERSE AUTOMÁTICAMENTE 🏀      ║");
        System.out.println("║                                                          ║");
        System.out.println("╚══════════════════════════════════════════════════════════╝");
        System.out.println(ANSI_RESET);
    }

    /**
     * Procesa los argumentos de línea de comandos
     */
    private static CommandLineOptions parseArguments(String[] args) {
        CommandLineOptions options = new CommandLineOptions();

        if (args.length == 0) {
            // Sin argumentos: modo cliente por defecto
            System.out.println(ANSI_YELLOW + "ℹ️  Sin argumentos - Iniciando como CLIENTE (modo por defecto)" + ANSI_RESET);
            return options;
        }

        for (int i = 0; i < args.length; i++) {
            String arg = args[i].toLowerCase();

            switch (arg) {
                // Modo servidor
                case SERVER_ARG_LONG:
                case SERVER_ARG_SHORT:
                    options.asServer = true;
                    System.out.println(ANSI_GREEN + "✓ Modo SERVIDOR seleccionado" + ANSI_RESET);
                    break;

                // Modo cliente (explícito)
                case CLIENT_ARG_LONG:
                case CLIENT_ARG_SHORT:
                    options.asServer = false;
                    System.out.println(ANSI_GREEN + "✓ Modo CLIENTE seleccionado" + ANSI_RESET);
                    break;

                // Ayuda
                case HELP_ARG_LONG:
                case HELP_ARG_SHORT:
                    options.showHelp = true;
                    return options;

                // Modo debug
                case DEBUG_ARG:
                    options.debug = true;
                    System.out.println(ANSI_YELLOW + "🐞 Modo DEBUG activado" + ANSI_RESET);
                    break;

                // Modo prueba
                case TEST_ARG:
                    options.test = true;
                    System.out.println(ANSI_PURPLE + "🧪 Modo PRUEBA activado" + ANSI_RESET);
                    break;

                // Conexión automática (formato host:puerto)
                case CONNECT_ARG_LONG:
                case CONNECT_ARG_SHORT:
                    if (i + 1 < args.length) {
                        String connectionString = args[++i];
                        parseConnectionString(connectionString, options);
                        options.autoConnect = true;
                        System.out.println(ANSI_GREEN + "✓ Conexión automática configurada" + ANSI_RESET);
                    } else {
                        System.err.println(ANSI_RED + "❌ Error: --connect requiere un argumento host:puerto" + ANSI_RESET);
                    }
                    break;

                // Host específico
                case HOST_ARG_LONG:
                    if (i + 1 < args.length) {
                        options.serverHost = args[++i];
                        options.autoConnect = true;
                        System.out.println(ANSI_GREEN + "✓ Host configurado: " + options.serverHost + ANSI_RESET);
                    } else {
                        System.err.println(ANSI_RED + "❌ Error: --host requiere una dirección" + ANSI_RESET);
                    }
                    break;

                // Puerto específico
                case PORT_ARG_LONG:
                    if (i + 1 < args.length) {
                        try {
                            options.serverPort = Integer.parseInt(args[++i]);
                            options.autoConnect = true;
                            System.out.println(ANSI_GREEN + "✓ Puerto configurado: " + options.serverPort + ANSI_RESET);
                        } catch (NumberFormatException e) {
                            System.err.println(ANSI_RED + "❌ Error: Puerto inválido: " + args[i] + ANSI_RESET);
                        }
                    } else {
                        System.err.println(ANSI_RED + "❌ Error: --port requiere un número" + ANSI_RESET);
                    }
                    break;

                default:
                    System.out.println(ANSI_YELLOW + "⚠️  Argumento desconocido: " + arg + ANSI_RESET);
            }
        }

        return options;
    }

    /**
     * Parsea una cadena de conexión en formato host:puerto
     */
    private static void parseConnectionString(String connectionString, CommandLineOptions options) {
        if (connectionString.contains(":")) {
            String[] parts = connectionString.split(":");
            options.serverHost = parts[0];
            try {
                options.serverPort = Integer.parseInt(parts[1]);
                System.out.println(ANSI_GREEN + "   Host: " + options.serverHost +
                        ", Puerto: " + options.serverPort + ANSI_RESET);
            } catch (NumberFormatException e) {
                System.err.println(ANSI_RED + "❌ Error: Puerto inválido en '" + connectionString + "'" + ANSI_RESET);
            }
        } else {
            options.serverHost = connectionString;
            System.out.println(ANSI_GREEN + "   Host: " + options.serverHost +
                    ", Puerto: " + options.serverPort + " (por defecto)" + ANSI_RESET);
        }
    }

    /**
     * Muestra la configuración seleccionada
     */
    private static void printConfiguration(CommandLineOptions options) {
        System.out.println(ANSI_CYAN);
        System.out.println("📋 CONFIGURACIÓN:");
        System.out.println("   • Modo: " + (options.asServer ? "SERVIDOR" : "CLIENTE"));

        if (options.asServer) {
            System.out.println("   • Puerto: " + options.serverPort);
            System.out.println("   • Esperando conexiones entrantes...");
        } else {
            System.out.println("   • Servidor objetivo: " + options.serverHost + ":" + options.serverPort);
            System.out.println("   • Conexión automática: " + (options.autoConnect ? "SÍ" : "NO (usa el botón Conectar)"));
        }

        System.out.println("   • Debug: " + (options.debug ? "SÍ" : "NO"));
        System.out.println("   • Modo prueba: " + (options.test ? "SÍ" : "NO"));
        System.out.println(ANSI_RESET);
    }

    /**
     * Muestra las instrucciones de uso
     */
    private static void printInstructions(CommandLineOptions options) {
        System.out.println(ANSI_YELLOW);
        System.out.println("📌 INSTRUCCIONES:");

        if (options.asServer) {
            System.out.println("   • El servidor está escuchando en puerto " + options.serverPort);
            System.out.println("   • Espera a que un cliente se conecte");
        } else {
            if (options.autoConnect) {
                System.out.println("   • Conectando automáticamente a " + options.serverHost + ":" + options.serverPort);
                System.out.println("   • Revisa la consola para ver el estado de la conexión");
            } else {
                System.out.println("   • Usa el botón 'Conectar' en la ventana para conectarte");
                System.out.println("   • Host: " + options.serverHost + " Puerto: " + options.serverPort);
            }
        }

        System.out.println("   • Usa 'Generar Pelota' para crear nuevas pelotas");
        System.out.println("   • Las pelotas DEBERÍAN moverse automáticamente");
        System.out.println("   • En el borde de transferencia, las pelotas pasarán al otro peer");

        if (options.test) {
            System.out.println("\n   🧪 MODO PRUEBA: Se generarán 3 pelotas automáticamente");
        }

        System.out.println(ANSI_RESET);
    }

    /**
     * Muestra la ayuda completa del programa
     */
    private static void printHelp() {
        System.out.println(ANSI_CYAN);
        System.out.println("╔══════════════════════════════════════════════════════════╗");
        System.out.println("║                    AYUDA DEL PROGRAMA                    ║");
        System.out.println("╚══════════════════════════════════════════════════════════╝");
        System.out.println();
        System.out.println("📌 DESCRIPCIÓN:");
        System.out.println("   Aplicación peer-to-peer donde las pelotas pueden pasar");
        System.out.println("   de una instancia a otra a través de los bordes.");
        System.out.println();
        System.out.println("📌 USO:");
        System.out.println("   java -jar p2pball.jar [opciones]");
        System.out.println();
        System.out.println("📌 OPCIONES:");
        System.out.println("   --server, -s          Iniciar como SERVIDOR");
        System.out.println("   --client, -c          Iniciar como CLIENTE (por defecto)");
        System.out.println("   --host <host>         Especificar host del servidor (solo cliente)");
        System.out.println("   --port <puerto>       Especificar puerto (por defecto: 8080)");
        System.out.println("   --connect <h:p>       Conectar automáticamente (formato host:puerto)");
        System.out.println("   --test                 Modo prueba (genera pelotas automáticamente)");
        System.out.println("   --debug                Activar modo debug (más mensajes)");
        System.out.println("   --help, -h            Mostrar esta ayuda");
        System.out.println();
        System.out.println("📌 EJEMPLOS DE CONEXIÓN:");
        System.out.println();
        System.out.println("   # TERMINAL 1 - Iniciar servidor");
        System.out.println("   java -jar p2pball.jar --server");
        System.out.println();
        System.out.println("   # TERMINAL 2 - Conectar cliente automáticamente");
        System.out.println("   java -jar p2pball.jar --connect localhost:8080");
        System.out.println();
        System.out.println("   # Servidor con prueba automática");
        System.out.println("   java -jar p2pball.jar --server --test");
        System.out.println();
        System.out.println("   # Cliente con prueba y conexión automática");
        System.out.println("   java -jar p2pball.jar --connect localhost:8080 --test");
        System.out.println();
        System.out.println("📌 CONTROLES EN LA INTERFAZ:");
        System.out.println("   • Conectar: Establece conexión con el peer");
        System.out.println("   • Desconectar: Cierra la conexión actual");
        System.out.println("   • Generar Pelota: Crea una nueva pelota");
        System.out.println("   • Salir: Cierra la aplicación");
        System.out.println();
        System.out.println("📌 COMPORTAMIENTO DE LAS PELOTAS:");
        System.out.println("   • Rebotan en todos los bordes EXCEPTO:");
        System.out.println("     - Servidor: borde derecho (pasa al cliente)");
        System.out.println("     - Cliente: borde izquierdo (pasa al servidor)");
        System.out.println(ANSI_RESET);
    }

    /**
     * Clase interna para almacenar las opciones de línea de comandos
     */
    private static class CommandLineOptions {
        boolean asServer = false;        // false = cliente, true = servidor
        boolean showHelp = false;
        boolean autoConnect = false;
        boolean debug = false;
        boolean test = false;
        String serverHost = "localhost";
        int serverPort = 8080;

        CommandLineOptions() {
            // Valores por defecto
        }
    }
}