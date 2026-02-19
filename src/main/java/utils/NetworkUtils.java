package utils;

import java.net.*;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;


import java.net.*;
import java.io.IOException;        // ← FALTABA ESTE
import java.net.ServerSocket;      // ← FALTABA ESTE
import java.net.SocketException;   // ← FALTABA ESTE
import java.net.InetAddress;       // ← FALTABA ESTE
import java.net.NetworkInterface;  // ← FALTABA ESTE
import java.net.UnknownHostException; // ← FALTABA ESTE
/**
 * Clase de utilidades para operaciones de red
 * Proporciona métodos para obtener IPs, verificar puertos, etc.
 */
public class NetworkUtils {

    private static final String TAG = "📡 NetworkUtils";

    /**
     * Obtiene la dirección IP local de la máquina
     * @return IP local como String (ej: "192.168.1.10")
     */
    public static String getLocalIP() {
        try {
            // 1. Intentar obtener IP por NetworkInterface (más fiable)
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();

            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();

                // Ignorar interfaces loopback (127.0.0.1) y las que no están activas
                if (iface.isLoopback() || !iface.isUp()) {
                    continue;
                }

                // Ignorar interfaces virtuales/docker
                if (iface.getDisplayName().toLowerCase().contains("docker") ||
                        iface.getDisplayName().toLowerCase().contains("virtual")) {
                    continue;
                }

                Enumeration<InetAddress> addresses = iface.getInetAddresses();

                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();

                    // Solo queremos IPv4
                    if (addr instanceof Inet4Address) {
                        String ip = addr.getHostAddress();
                        System.out.println(TAG + ": IP encontrada: " + ip +
                                " (interfaz: " + iface.getDisplayName() + ")");
                        return ip;
                    }
                }
            }

            // 2. Fallback: usar InetAddress.getLocalHost()
            InetAddress localHost = InetAddress.getLocalHost();
            String ip = localHost.getHostAddress();
            System.out.println(TAG + ": Usando IP por defecto: " + ip);
            return ip;

        } catch (SocketException | UnknownHostException e) {
            System.err.println(TAG + ": Error obteniendo IP local: " + e.getMessage());
            return "127.0.0.1"; // Fallback a localhost
        }
    }

    /**
     * Obtiene TODAS las IPs locales (útil para depuración)
     * @return Lista de IPs encontradas
     */
    public static List<String> getAllLocalIPs() {
        List<String> ips = new ArrayList<>();

        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();

            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();

                Enumeration<InetAddress> addresses = iface.getInetAddresses();

                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();

                    if (addr instanceof Inet4Address) {
                        ips.add(addr.getHostAddress() + " (" + iface.getDisplayName() + ")");
                    }
                }
            }
        } catch (SocketException e) {
            System.err.println(TAG + ": Error obteniendo IPs: " + e.getMessage());
        }

        return ips;
    }

    /**
     * Verifica si un puerto está disponible (no está en uso)
     * @param port Número de puerto a verificar
     * @return true si está disponible, false si está ocupado
     */
    public static boolean isPortAvailable(int port) {
        if (port < 1 || port > 65535) {
            System.err.println(TAG + ": Puerto inválido: " + port);
            return false;
        }

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            serverSocket.setReuseAddress(true);
            System.out.println(TAG + ": Puerto " + port + " está DISPONIBLE");
            return true;
        } catch (IOException e) {
            System.err.println(TAG + ": Puerto " + port + " está OCUPADO: " + e.getMessage());
            return false;
        }
    }

    /**
     * Obtiene el nombre del host local
     * @return Nombre del host
     */
    public static String getHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return "localhost";
        }
    }

    /**
     * Verifica si una IP es reachable (se puede conectar)
     * @param ip Dirección IP
     * @param timeout Tiempo máximo en ms
     * @return true si es reachable
     */
    public static boolean isReachable(String ip, int timeout) {
        try {
            InetAddress addr = InetAddress.getByName(ip);
            return addr.isReachable(timeout);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Convierte una IP de String a bytes
     * @param ip Dirección IP en formato "192.168.1.1"
     * @return Array de 4 bytes
     */
    public static byte[] ipToBytes(String ip) {
        String[] parts = ip.split("\\.");
        byte[] bytes = new byte[4];

        for (int i = 0; i < 4; i++) {
            bytes[i] = (byte) Integer.parseInt(parts[i]);
        }

        return bytes;
    }

    /**
     * Convierte bytes a String IP
     * @param bytes Array de 4 bytes
     * @return IP en formato "192.168.1.1"
     */
    public static String bytesToIp(byte[] bytes) {
        return (bytes[0] & 0xFF) + "." +
                (bytes[1] & 0xFF) + "." +
                (bytes[2] & 0xFF) + "." +
                (bytes[3] & 0xFF);
    }

    /**
     * Obtiene información detallada de red para depuración
     * @return String con información de red
     */
    public static String getNetworkInfo() {
        StringBuilder sb = new StringBuilder();
        sb.append("📡 INFORMACIÓN DE RED:\n");

        try {
            sb.append("  Hostname: ").append(getHostName()).append("\n");
            sb.append("  IP Local: ").append(getLocalIP()).append("\n");
            sb.append("  Puertos disponibles: verificando...\n");

            // Verificar puertos comunes
            int[] commonPorts = {8080, 9090, 3000, 5000, 8000};
            for (int port : commonPorts) {
                sb.append("    Puerto ").append(port).append(": ")
                        .append(isPortAvailable(port) ? "DISPONIBLE" : "OCUPADO")
                        .append("\n");
            }

        } catch (Exception e) {
            sb.append("  Error: ").append(e.getMessage()).append("\n");
        }

        return sb.toString();
    }

    /**
     * Método de prueba para verificar funcionamiento
     */
    public static void main(String[] args) {
        System.out.println(getNetworkInfo());
    }
}
