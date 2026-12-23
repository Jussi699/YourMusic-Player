package yourmusic.service.widget;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import yourmusic.config.AppSettings;
import yourmusic.domain.model.TrackEntry;

import java.util.Locale;

public class WidgetService {
    private Stage widgetStage;
    private VBox content;
    private HBox trackNameRow;
    private Label trackName;
    private VBox progressSection;
    private ProgressBar trackProgress;
    private Label elapsedTime;
    private Label duration;
    private HBox volumeSection;
    private ProgressBar volumeProgress;
    private Label volumeValue;
    private Label emptyMark;

    public Stage getWidgetStage(Stage ownerStage, TrackEntry currentTrack, AppSettings.WidgetDisplaySettings displaySettings) {
        if (widgetStage == null) {
            widgetStage = new Stage();
            widgetStage.initOwner(ownerStage);
            widgetStage.setAlwaysOnTop(true);
            widgetStage.initStyle(StageStyle.TRANSPARENT);

            trackName = new Label();
            trackName.setMaxWidth(Double.MAX_VALUE);
            trackName.getStyleClass().add("widget-track-name");
            Label musicMark = new Label("♫");
            musicMark.getStyleClass().add("widget-music-mark");
            trackNameRow = new HBox(9, musicMark, trackName);
            trackNameRow.setAlignment(Pos.CENTER_LEFT);
            trackNameRow.getStyleClass().add("widget-track-row");
            HBox.setHgrow(trackName, Priority.ALWAYS);

            trackProgress = new ProgressBar(0);
            trackProgress.setMaxWidth(Double.MAX_VALUE);
            trackProgress.getStyleClass().add("widget-progress");
            elapsedTime = new Label("00:00");
            elapsedTime.getStyleClass().add("widget-time");
            duration = new Label("00:00");
            duration.getStyleClass().add("widget-time");
            HBox timeLabels = new HBox(elapsedTime, duration);
            timeLabels.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(elapsedTime, Priority.ALWAYS);
            elapsedTime.setMaxWidth(Double.MAX_VALUE);
            elapsedTime.setAlignment(Pos.CENTER_LEFT);
            duration.setAlignment(Pos.CENTER_RIGHT);
            progressSection = new VBox(4, trackProgress, timeLabels);

            Label volumeLabel = new Label("VOL");
            volumeLabel.getStyleClass().add("widget-volume-label");
            volumeProgress = new ProgressBar(0);
            volumeProgress.setMaxWidth(Double.MAX_VALUE);
            volumeProgress.getStyleClass().add("widget-progress");
            volumeValue = new Label("0%");
            volumeValue.getStyleClass().add("widget-volume-value");
            volumeSection = new HBox(9, volumeLabel, volumeProgress, volumeValue);
            volumeSection.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(volumeProgress, Priority.ALWAYS);

            emptyMark = new Label("♫");
            emptyMark.getStyleClass().add("widget-empty-mark");
            content = new VBox(9);
            content.getStyleClass().add("widget-card");
            content.setAlignment(Pos.CENTER_LEFT);
            content.getChildren().setAll(trackNameRow, progressSection, volumeSection, emptyMark);
            Scene scene = new Scene(content);
            scene.setFill(Color.TRANSPARENT);
            var stylesheet = WidgetService.class.getResource("/style.css");

            if (stylesheet != null) {
                scene.getStylesheets().add(stylesheet.toExternalForm());
            }

            widgetStage.setScene(scene);
            updateTrackName(currentTrack);
        }

        updateDisplaySettings(displaySettings);
        return widgetStage;
    }

    public void updateTrackName(TrackEntry track) {
        if (trackName != null) {
            trackName.setText(track == null ? "Nothing playing" : track.name());
        }
    }

    public void updatePlaybackPosition(double currentSeconds, double totalSeconds) {
        if (trackProgress == null) {
            return;
        }
        double progress = totalSeconds > 0 && Double.isFinite(totalSeconds)
                ? Math.clamp(currentSeconds / totalSeconds, 0.0, 1.0)
                : 0.0;
        trackProgress.setProgress(progress);
        elapsedTime.setText(formatTime(currentSeconds));
        duration.setText(formatTime(totalSeconds));
    }

    public void updateVolume(double percent) {
        if (volumeProgress == null) {
            return;
        }
        double normalized = Double.isFinite(percent) ? Math.clamp(percent / 100.0, 0.0, 1.0) : 0.0;
        volumeProgress.setProgress(normalized);
        volumeValue.setText(String.format(Locale.ROOT, "%.0f%%", normalized * 100.0));
    }

    public void updateDisplaySettings(AppSettings.WidgetDisplaySettings displaySettings) {
        if (content == null) {
            return;
        }
        widgetStage.setOpacity(displaySettings.opacity());
        setVisible(trackNameRow, displaySettings.showTrackName());
        setVisible(progressSection, displaySettings.showProgress());
        setVisible(volumeSection, displaySettings.showVolume());
        emptyMark.setVisible(!displaySettings.showTrackName()
                && !displaySettings.showProgress()
                && !displaySettings.showVolume());
        emptyMark.setManaged(emptyMark.isVisible());
        content.getStyleClass().remove("widget-card-empty");
        if (emptyMark.isVisible()) {
            content.getStyleClass().add("widget-card-empty");
            content.setAlignment(Pos.CENTER);
        } else {
            content.setAlignment(Pos.CENTER_LEFT);
        }
        if (widgetStage.isShowing()) {
            widgetStage.sizeToScene();
        }
    }

    public Node getContent() {
        return content;
    }

    private static void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private static String formatTime(double seconds) {
        int totalSeconds = Double.isFinite(seconds) ? Math.max(0, (int) seconds) : 0;
        return String.format(Locale.ROOT, "%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }
}
