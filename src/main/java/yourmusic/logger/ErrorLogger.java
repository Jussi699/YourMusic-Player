package yourmusic.logger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ErrorLogger {
    static {
        String appData = System.getenv("APPDATA");
        String home = System.getProperty("user.home");
        Path logDirectory;

        if (appData != null && !appData.isBlank()) {
            logDirectory = Path.of(appData, "your-music", "logs");
        } else if (isWindows()) {
            logDirectory = Path.of(home, "AppData", "Roaming", "your-music", "logs");
        } else if (isMac()) {
            logDirectory = Path.of(home, "Library", "Application Support", "your-music", "logs");
        } else {
            logDirectory = Path.of(home, ".local", "share", "your-music", "logs");
        }

        logDirectory = logDirectory.toAbsolutePath().normalize();
        try {
            Files.createDirectories(logDirectory);
        } catch (IOException | SecurityException e) {
            System.err.println("Could not create log directory: " + logDirectory);
            e.printStackTrace(System.err);
        }
        System.setProperty("YOUR_MUSIC_LOG_DIR", logDirectory.toString());
    }

    private static final Logger logger = LoggerFactory.getLogger(ErrorLogger.class);

    public enum Level {
        DEBUG, INFO, WARN, ERROR
    }

    public static void log(int errorCode, Level level, String message) {
        String msg = String.format("[%s] [%d] %s", level, errorCode, message);

        switch (level) {
            case DEBUG:
                logger.debug(msg);
                break;
            case INFO:
                logger.info(msg);
                break;
            case WARN:
                logger.warn(msg);
                break;
            case ERROR:
                logger.error(msg);
                break;
        }
    }

    public static void logError(int errorCode, String message, Throwable t) {
        String msg = String.format("[ERROR] [%d] %s", errorCode, message);
        logger.error(msg, t);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static boolean isMac() {
        String os = System.getProperty("os.name", "").toLowerCase();
        return os.contains("mac") || os.contains("darwin");
    }
}
