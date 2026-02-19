package org.example;

import mastercontroller.MasterController;
import utils.NetworkUtils;

/**
 * Clase principal de la aplicación Peer-to-Peer Ball Game
 *
 * Ahora la aplicación DELEGA en la interfaz gráfica la elección del rol.
 * El usuario seleccionará "Servidor" o "Cliente" desde la ventana.
 *
 * Uso:
 *   java -jar p2pball.jar              (inicia sin rol predefinido)
 *   java -jar p2pball.jar --help       (muestra ayuda)
 *   java -jar p2pball.jar --debug      (modo debug)
 *   java -jar p2pball.jar --test       (modo prueba - genera pelotas automáticas)
 */
public class Main {

    // Constantes para los argumentos
    private static final String HELP_ARG_LONG = "--help";
    private static final String HELP_ARG_SHORT = "-h";
    private static final String DEBUG_ARG = "--debug";
    private static final String TEST_ARG = "--test";
    private static final String INFO_ARG = "--info";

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

            // Mostrar información de red si se solicita
            if (options.showInfo) {
                System.out.println(NetworkUtils.getNetworkInfo());
                System.out.println("\n¿Quieres iniciar la aplicación? (s/n): ");
                try {
                    int c = System.in.read();
                    if (c != 's' && c != 'S') {
                        System.exit(0);
                    }
                } catch (Exception e) {
                    // Continuar de todas formas
                }
            }

            // Mostrar configuración
            printConfiguration(options);

            // ============================================================
            // LO MÁS IMPORTANTE: CREAR E INICIAR EL MASTERCONTROLLER
            // ============================================================

            System.out.println(ANSI_GREEN + "\n🚀 CREANDO MASTERCONTROLLER..." + ANSI_RESET);
            MasterController masterController = new MasterController();

            // Iniciar la aplicación SIN modo predefinido (false temporal)
            // El usuario elegirá Servidor/Cliente desde la interfaz
            System.out.println(ANSI_PURPLE + "📡 INICIANDO APLICACIÓN - Esperando selección de rol en la interfaz" + ANSI_RESET);
            masterController.startApplication(false); // false es temporal, el rol se elige en UI

            // Si es modo prueba, generar pelotas automáticamente después de un momento
            if (testMode) {
                startTestMode(masterController);
            }

            // Mostrar instrucciones
            printInstructions();

            // Mostrar información de red útil
            System.out.println(ANSI_CYAN + "\n🌐 INFORMACIÓN DE RED:" + ANSI_RESET);
            System.out.println("   • Tu IP local: " + ANSI_GREEN + NetworkUtils.getLocalIP() + ANSI_RESET);
            System.out.println("   • Hostname: " + NetworkUtils.getHostName());

            // Verificar puertos comunes
            System.out.println("   • Puertos disponibles: ");
            int[] commonPorts = {8080, 9090, 3000, 5000, 8000};
            for (int port : commonPorts) {
                String status = NetworkUtils.isPortAvailable(port) ?
                        ANSI_GREEN + "DISPONIBLE" + ANSI_RESET :
                        ANSI_RED + "OCUPADO" + ANSI_RESET;
                System.out.println("     - Puerto " + port + ": " + status);
            }

            System.out.println(ANSI_GREEN + "\n✅✅✅ APLICACIÓN INICIADA CORRECTAMENTE ✅✅✅" + ANSI_RESET);
            System.out.println(ANSI_YELLOW + "🔍 Revisa la ventana para seleccionar el rol (Servidor/Cliente)" + ANSI_RESET);

        } catch (Exception e) {
            System.err.println(ANSI_RED + "\n❌ ERROR FATAL:" + ANSI_RESET);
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
     * Muestra el banner de inicio
     */
    private static void printBanner() {
        System.out.println(ANSI_CYAN);
        System.out.println("╔══════════════════════════════════════════════════════════╗");
        System.out.println("║                                                          ║");
        System.out.println("║     🎮 PEER-TO-PEER BALL GAME - VERSIÓN 2.0             ║");
        System.out.println("║                                                          ║");
        System.out.println("║     Conexión entre dispositivos vía TCP/IP              ║");
        System.out.println("║     Elige el rol en la interfaz gráfica                 ║");
        System.out.println("║                                                          ║");
        System.out.println("║     🏀  SERVIDOR: espera conexiones                      ║");
        System.out.println("║     🏀  CLIENTE:  conecta al servidor                    ║");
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
            // Sin argumentos: modo normal, elige rol en UI
            System.out.println(ANSI_YELLOW + "ℹ️  Sin argumentos - Modo interactivo (elige rol en la ventana)" + ANSI_RESET);
            return options;
        }

        for (int i = 0; i < args.length; i++) {
            String arg = args[i].toLowerCase();

            switch (arg) {
                case HELP_ARG_LONG:
                case HELP_ARG_SHORT:
                    options.showHelp = true;
                    return options;

                case DEBUG_ARG:
                    options.debug = true;
                    System.out.println(ANSI_YELLOW + "🐞 Modo DEBUG activado" + ANSI_RESET);
                    break;

                case TEST_ARG:
                    options.test = true;
                    System.out.println(ANSI_PURPLE + "🧪 Modo PRUEBA activado (generará pelotas automáticas)" + ANSI_RESET);
                    break;

                case INFO_ARG:
                    options.showInfo = true;
                    System.out.println(ANSI_BLUE + "ℹ️  Mostrando información de red" + ANSI_RESET);
                    break;

                default:
                    System.out.println(ANSI_YELLOW + "⚠️  Argumento desconocido: " + arg + ANSI_RESET);
                    System.out.println(ANSI_YELLOW + "   Usa --help para ver las opciones disponibles" + ANSI_RESET);
            }
        }

        return options;
    }

    /**
     * Inicia el modo de prueba generando pelotas automáticamente
     */
    private static void startTestMode(MasterController masterController) {
        System.out.println(ANSI_PURPLE + "\n🧪🧪🧪 MODO PRUEBA ACTIVADO 🧪🧪🧪" + ANSI_RESET);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // Esperar a que la GUI se inicialice
                    System.out.println(ANSI_PURPLE + "🧪 Esperando 3 segundos para inicializar GUI..." + ANSI_RESET);
                    Thread.sleep(3000);

                    for (int i = 1; i <= 3; i++) {
                        System.out.println(ANSI_PURPLE + "🧪 Generando pelota de prueba #" + i + ANSI_RESET);

                        if (masterController.getController() != null) {
                            masterController.getController().generateNewBall();
                        }

                        Thread.sleep(1500);
                    }

                    System.out.println(ANSI_PURPLE + "\n🧪✅ 3 pelotas de prueba generadas" + ANSI_RESET);
                    System.out.println(ANSI_PURPLE + "🧪 Las pelotas DEBEN moverse automáticamente" + ANSI_RESET);

                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            }
        }).start();
    }

    /**
     * Muestra la configuración actual
     */
    private static void printConfiguration(CommandLineOptions options) {
        System.out.println(ANSI_CYAN);
        System.out.println("📋 CONFIGURACIÓN:");
        System.out.println("   • Modo: " + ANSI_YELLOW + "INTERACTIVO (elige en la ventana)" + ANSI_CYAN);
        System.out.println("   • Debug: " + (options.debug ? ANSI_GREEN + "SÍ" : ANSI_RED + "NO") + ANSI_CYAN);
        System.out.println("   • Modo prueba: " + (options.test ? ANSI_GREEN + "SÍ" : ANSI_RED + "NO") + ANSI_CYAN);
        System.out.println(ANSI_RESET);
    }

    /**
     * Muestra las instrucciones de uso
     */
    private static void printInstructions() {
        System.out.println(ANSI_YELLOW);
        System.out.println("📌 INSTRUCCIONES DE USO:");
        System.out.println();
        System.out.println("   🔴 Para actuar como SERVIDOR:");
        System.out.println("      1. En la ventana, selecciona 'Servidor'");
        System.out.println("      2. Elige un puerto (ej: 8080)");
        System.out.println("      3. Haz clic en 'Abrir Puerto'");
        System.out.println("      4. Espera a que un cliente se conecte");
        System.out.println();
        System.out.println("   🔵 Para actuar como CLIENTE:");
        System.out.println("      1. En la ventana, selecciona 'Cliente'");
        System.out.println("      2. Introduce la IP del servidor (ej: 192.168.1.10)");
        System.out.println("      3. Introduce el puerto del servidor (ej: 8080)");
        System.out.println("      4. Haz clic en 'Conectar a Servidor'");
        System.out.println();
        System.out.println("   🏀 Controles del juego:");
        System.out.println("      • 'Generar Pelota': crea una nueva pelota");
        System.out.println("      • 'Desconectar': cierra la conexión actual");
        System.out.println("      • 'Salir': cierra la aplicación");
        System.out.println();
        System.out.println("   🌍 Transferencia de pelotas:");
        System.out.println("      • SERVIDOR: las pelotas PASAN AL CLIENTE por el borde DERECHO");
        System.out.println("      • CLIENTE:  las pelotas PASAN AL SERVIDOR por el borde IZQUIERDO");
        System.out.println(ANSI_RESET);
    }

    /**
     * Muestra la ayuda completa
     */
    private static void printHelp() {
        System.out.println(ANSI_CYAN);
        System.out.println("╔══════════════════════════════════════════════════════════╗");
        System.out.println("║                    AYUDA DEL PROGRAMA                    ║");
        System.out.println("╚══════════════════════════════════════════════════════════╝");
        System.out.println();
        System.out.println("📌 DESCRIPCIÓN:");
        System.out.println("   Aplicación peer-to-peer donde las pelotas pueden pasar");
        System.out.println("   de un dispositivo a otro a través de los bordes.");
        System.out.println();
        System.out.println("📌 USO:");
        System.out.println("   java -jar p2pball.jar [opciones]");
        System.out.println();
        System.out.println("📌 OPCIONES:");
        System.out.println("   --help, -h     Mostrar esta ayuda");
        System.out.println("   --debug        Activar modo debug (más mensajes)");
        System.out.println("   --test         Modo prueba (genera pelotas automáticas)");
        System.out.println("   --info         Mostrar información de red");
        System.out.println();
        System.out.println("📌 NOTA:");
        System.out.println("   El rol (Servidor/Cliente) se elige en la interfaz gráfica.");
        System.out.println("   No es necesario especificarlo como argumento.");
        System.out.println();
        System.out.println("📌 EJEMPLOS:");
        System.out.println();
        System.out.println("   # Iniciar normalmente (elegirás rol en la ventana)");
        System.out.println("   java -jar p2pball.jar");
        System.out.println();
        System.out.println("   # Iniciar con modo prueba");
        System.out.println("   java -jar p2pball.jar --test");
        System.out.println();
        System.out.println("   # Iniciar con información de red");
        System.out.println("   java -jar p2pball.jar --info");
        System.out.println();
        System.out.println("   # Iniciar con debug");
        System.out.println("   java -jar p2pball.jar --debug");
        System.out.println(ANSI_RESET);
    }

    /**
     * Clase para opciones de línea de comandos
     */
    private static class CommandLineOptions {
        boolean showHelp = false;
        boolean debug = false;
        boolean test = false;
        boolean showInfo = false;
    }
}