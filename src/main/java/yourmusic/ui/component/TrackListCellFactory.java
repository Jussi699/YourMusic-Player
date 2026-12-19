package yourmusic.ui.component;

import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import yourmusic.domain.model.TrackEntry;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class TrackListCellFactory {
    private final Set<String> favoritePaths;
    private final BooleanSupplier favoritesView;
    private final Consumer<TrackEntry> toggleFavorite;
    private final Consumer<TrackEntry> removeMissingFavorite;

    public TrackListCellFactory(
            Set<String> favoritePaths,
            BooleanSupplier favoritesView,
            Consumer<TrackEntry> toggleFavorite,
            Consumer<TrackEntry> removeMissingFavorite) {
        this.favoritePaths = favoritePaths;
        this.favoritesView = favoritesView;
        this.toggleFavorite = toggleFavorite;
        this.removeMissingFavorite = removeMissingFavorite;
    }

    public void install(ListView<TrackEntry> listView) {
        listView.setCellFactory(_ -> new ListCell<>() {
            @Override
            protected void updateItem(TrackEntry track, boolean empty) {
                super.updateItem(track, empty);
                if (empty || track == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                Label name = new Label(track.name());
                name.getStyleClass().add("track-name");
                if (!track.isAvailable()) {
                    name.getStyleClass().add("track-unavailable");
                }

                Button action = new Button();
                action.getStyleClass().add("track-action");
                boolean missingFavorite = !track.isAvailable() && favoritesView.getAsBoolean();
                if (missingFavorite) {
                    action.setText("×");
                    action.setAccessibleText("Remove missing favorite");
                    action.setOnAction(_ -> removeMissingFavorite.accept(track));
                } else {
                    boolean favorite = favoritePaths.contains(track.path());
                    action.setText(favorite ? "★" : "☆");
                    action.setAccessibleText(favorite ? "Remove from favorites" : "Add to favorites");
                    action.setOnAction(_ -> toggleFavorite.accept(track));
                }
                action.setOnMousePressed(Event::consume);
                action.setFocusTraversable(false);

                HBox row = missingFavorite
                        ? new HBox(8, name, action)
                        : new HBox(8, action, name);
                HBox.setHgrow(name, Priority.ALWAYS);
                row.setAlignment(Pos.CENTER_LEFT);
                name.setMaxWidth(Double.MAX_VALUE);
                setText(null);
                setGraphic(row);
            }
        });
    }
}
