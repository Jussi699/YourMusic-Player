package yourmusic.ui.controller;

import javafx.scene.control.ToggleButton;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;
import yourmusic.config.AppSettings;
import yourmusic.domain.model.TrackEntry;
import yourmusic.service.widget.WidgetService;

public class DesktopWidgetController {
    private final WidgetService service = new WidgetService();
    private final Stage ownerStage;
    private final ToggleButton widgetToggle;
    private final TrackEntry currentTrack;
    private final AppSettings.WidgetDisplaySettings displaySettings;
    private final double currentSeconds;
    private final double totalSeconds;
    private final double volume;
    private Stage widgetStage;

    private double xOffset = 0;
    private double yOffset = 0;

    public DesktopWidgetController(
            Stage ownerStage,
            ToggleButton widgetToggle,
            TrackEntry currentTrack,
            AppSettings.WidgetDisplaySettings displaySettings,
            double currentSeconds,
            double totalSeconds,
            double volume) {
        this.ownerStage = ownerStage;
        this.widgetToggle = widgetToggle;
        this.currentTrack = currentTrack;
        this.displaySettings = displaySettings;
        this.currentSeconds = currentSeconds;
        this.totalSeconds = totalSeconds;
        this.volume = volume;
    }

    public void init() {
        widgetStage = service.getWidgetStage(ownerStage, currentTrack, displaySettings);
        widgetStage.setOnHidden(_ -> widgetToggle.setSelected(false));
        service.updatePlaybackPosition(currentSeconds, totalSeconds);
        service.updateVolume(volume);

        var content = service.getContent();

        content.setOnMousePressed(event -> {
            xOffset = event.getSceneX();
            yOffset = event.getSceneY();
        });

        content.setOnMouseDragged(event -> {
            widgetStage.setX(event.getScreenX() - xOffset);
            widgetStage.setY(event.getScreenY() - yOffset);
        });

        widgetStage.show();
        widgetStage.sizeToScene();
        Rectangle2D screenBounds = Screen.getScreensForRectangle(
                        ownerStage.getX(), ownerStage.getY(), ownerStage.getWidth(), ownerStage.getHeight())
                .stream()
                .findFirst()
                .orElse(Screen.getPrimary())
                .getVisualBounds();
        widgetStage.setX(screenBounds.getMaxX() - widgetStage.getWidth() - 18);
        widgetStage.setY(screenBounds.getMaxY() - widgetStage.getHeight() - 48);
    }

    public void callChangeNameMusic(TrackEntry track) {
        service.updateTrackName(track);
        service.updatePlaybackPosition(0, 0);
    }

    public void updatePlaybackPosition(double currentSeconds, double totalSeconds) {
        service.updatePlaybackPosition(currentSeconds, totalSeconds);
    }

    public void updateVolume(double volume) {
        service.updateVolume(volume);
    }

    public void updateDisplaySettings(AppSettings.WidgetDisplaySettings displaySettings) {
        service.updateDisplaySettings(displaySettings);
    }

    public void close() {
        if (widgetStage != null) {
            widgetStage.close();
            widgetStage = null;
        }
    }
}
