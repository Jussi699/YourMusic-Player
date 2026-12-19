package yourmusic.domain.playback;

import javafx.application.Platform;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;
import yourmusic.domain.model.TrackEntry;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class TrackNavigator {
    private final Deque<TrackEntry> playHistory = new ArrayDeque<>();
    private final Random random = new Random();
    private final ListView<TrackEntry> listView;
    private final ToggleButton repeatButton;
    private final ToggleButton randomButton;
    private final Consumer<Boolean> internalSelectionChange;
    private final BooleanSupplier folderRandom;
    private TrackEntry currentSong;

    public TrackNavigator(
            ListView<TrackEntry> listView,
            ToggleButton repeatButton,
            ToggleButton randomButton,
            Consumer<Boolean> internalSelectionChange,
            BooleanSupplier folderRandom) {
        this.listView = listView;
        this.repeatButton = repeatButton;
        this.randomButton = randomButton;
        this.internalSelectionChange = internalSelectionChange;
        this.folderRandom = folderRandom;
    }

    public void clear(TrackEntry newCurrent) {
        playHistory.clear();
        currentSong = newCurrent;
    }

    public void setCurrentSong(TrackEntry track) {
        currentSong = track;
    }

    public void rememberCurrentTrack(boolean addOnlyIfDifferent) {
        if (currentSong == null) {
            return;
        }
        if (!addOnlyIfDifferent || playHistory.isEmpty() || !currentSong.equals(playHistory.peek())) {
            playHistory.push(currentSong);
        }
    }

    public void playNext() {
        if (listView.getItems().isEmpty()) {
            return;
        }
        rememberCurrentTrack(false);
        if (randomButton.isSelected()) {
            playRandom();
            return;
        }

        int currentIndex = listView.getSelectionModel().getSelectedIndex();
        int nextIndex = currentIndex < 0 ? 0 : (currentIndex + 1) % listView.getItems().size();
        select(nextIndex);
    }

    public void playPrevious() {
        if (listView.getItems().isEmpty()) {
            return;
        }
        while (!playHistory.isEmpty()) {
            TrackEntry previousSong = playHistory.pop();
            if (previousSong != null
                    && !previousSong.equals(currentSong)
                    && listView.getItems().contains(previousSong)) {
                select(previousSong);
                return;
            }
        }

        int currentIndex = listView.getSelectionModel().getSelectedIndex();
        int previousIndex = currentIndex < 0
                ? listView.getItems().size() - 1
                : (currentIndex - 1 + listView.getItems().size()) % listView.getItems().size();
        if (previousIndex != currentIndex) {
            TrackEntry fallback = listView.getItems().get(previousIndex);
            if (!fallback.equals(currentSong)) {
                select(fallback);
            }
        }
    }

    void playRandom() {
        if (listView.getItems().isEmpty()) {
            return;
        }
        rememberCurrentTrack(true);

        int currentIndex = listView.getSelectionModel().getSelectedIndex();
        Path currentDirectory = currentSong == null ? null : Path.of(currentSong.path()).getParent();
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < listView.getItems().size(); i++) {
            TrackEntry candidate = listView.getItems().get(i);
            if (!candidate.isAvailable() || i == currentIndex) {
                continue;
            }
            if (folderRandom.getAsBoolean() && currentDirectory != null
                    && !Objects.equals(currentDirectory, Path.of(candidate.path()).getParent())) {
                continue;
            }
            candidates.add(i);
        }
        if (candidates.isEmpty() && currentIndex >= 0) {
            for (int i = 0; i < listView.getItems().size(); i++) {
                if (i != currentIndex && listView.getItems().get(i).isAvailable()) {
                    candidates.add(i);
                }
            }
        }
        if (candidates.isEmpty()) {
            if (currentIndex >= 0 || !listView.getItems().getFirst().isAvailable()) {
                return;
            }
            candidates.add(0);
        }
        select(candidates.get(random.nextInt(candidates.size())));
    }

    public void handleTrackEnd(MediaPlayer player) {
        if (repeatButton.isSelected()) {
            player.seek(Duration.ZERO);
            player.play();
            return;
        }
        if (randomButton.isSelected()) {
            playRandom();
            return;
        }

        rememberCurrentTrack(false);
        int nextIndex = (listView.getSelectionModel().getSelectedIndex() + 1)
                % listView.getItems().size();
        select(nextIndex);
    }

    private void select(int index) {
        internalSelectionChange.accept(true);
        listView.getSelectionModel().clearSelection();
        Platform.runLater(() -> listView.getSelectionModel().select(index));
    }

    private void select(TrackEntry track) {
        internalSelectionChange.accept(true);
        listView.getSelectionModel().clearSelection();
        Platform.runLater(() -> listView.getSelectionModel().select(track));
    }
}
