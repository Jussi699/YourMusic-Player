package yourmusic.ui.controller;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.beans.value.ChangeListener;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.media.MediaPlayer;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import yourmusic.domain.playback.TrackNavigator;
import yourmusic.logger.ErrorLogger;
import yourmusic.search.TrackSearchEngine;
import yourmusic.service.library.FolderMusic;
import yourmusic.service.playback.MusicPlayer;
import yourmusic.domain.model.TrackEntry;
import yourmusic.ui.component.TrackListCellFactory;
import yourmusic.util.SetupItems;
import yourmusic.data.LibraryStore;
import yourmusic.config.AppSettings;
import yourmusic.data.AppSettingsStore;
import yourmusic.hotkey.GlobalHotkeyManager;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

public class PlayerController {
    private static final String ICON_PAUSE = "M6 3 h3 a1 1 0 0 1 1 1 v16 a1 1 0 0 1 -1 1 h-3 a1 1 0 0 1 -1 -1 v-16 a1 1 0 0 1 1 -1 z M15 3 h3 a1 1 0 0 1 1 1 v16 a1 1 0 0 1 -1 1 h-3 a1 1 0 0 1 -1 -1 v-16 a1 1 0 0 1 1 -1 z";
    private static final String ICON_PLAY = "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z";
    private static final double VOLUME_SLIDER_MAX = 100.0;
    private static final double MAX_MEDIA_GAIN = 0.40;

    private final Set<String> favoritePaths = new LinkedHashSet<>();
    private final ObservableList<TrackEntry> masterSongs = FXCollections.observableArrayList();
    private final FilteredList<TrackEntry> filteredSongs = new FilteredList<>(masterSongs, _ -> true);
    private final GlobalHotkeyManager globalHotkeyManager = new GlobalHotkeyManager();

    @FXML private Button btnPreviousMusic;
    @FXML private Button btnNextMusic;
    @FXML private Button btnFolderButton;
    @FXML private Button btnCurrentTrack;
    @FXML private ToggleButton btnRepeatMusic, btnPauseUnpause;
    @FXML private ToggleButton btnRandomMusic;
    @FXML private Slider timeLineMusic;
    @FXML private Slider volumeMusic;
    @FXML private StackPane mainStackPane;
    @FXML private ProgressBar progressTimeline;
    @FXML private ProgressBar progressVolume;
    @FXML private ListView<TrackEntry> listView;
    @FXML private TextField fieldSearch;
    @FXML private SVGPath iconPlayPause;
    @FXML public Label labelTimeStart;
    @FXML public Label labelTimeEnd;

    private List<String> musicData = new ArrayList<>();
    private List<String> scannedMusicData = new ArrayList<>();
    private ChangeListener<Duration> currentTimeListener;
    private EventHandler<KeyEvent> keyPressedHandler;

    private TrackSearchEngine trackSearchEngine;
    private TrackNavigator trackNavigator;
    private MediaPlayer currentPlayer;
    private PauseTransition trackEndDelay;
    private Scene appScene;
    private Parent settingsPage;
    private SettingsController settingsController;
    private LibraryStore.FilterSettings activeFilters = new LibraryStore.FilterSettings(false, List.of(), "", "");

    private AppSettings appSettings = AppSettings.defaults();
    private TrackEntry currentSong = null;
    private double currentTrackPosition;
    private double currentTrackDuration;

    private boolean cleanupBound = false;
    private boolean internalSelectionChange = false;
    private boolean updatingSearchFilter = false;
    private boolean settingsOpen;
    private boolean favoritesView;

    @FXML
    void initialize() {
        listView.setItems(filteredSongs);
        trackSearchEngine = new TrackSearchEngine(
                masterSongs, filteredSongs, listView, fieldSearch);
        new TrackListCellFactory(
                favoritePaths,
                () -> favoritesView,
                this::toggleFavorite,
                this::removeMissingFavorite).install(listView);
        trackNavigator = new TrackNavigator(
                listView,
                btnRepeatMusic,
                btnRandomMusic,
                value -> internalSelectionChange = value,
                () -> appSettings.folderRandom());

        reInitialize();
        setupTimelineBehavior();
        SetupItems.bindSliderToProgressBar(volumeMusic, progressVolume);
        SetupItems.bindSliderToProgressBar(timeLineMusic, progressTimeline);

        initListenerListView();
        initListenerVolumeMusic();

        btnNextMusic.setOnAction(_ -> playNext());
        btnPreviousMusic.setOnAction(_ -> playPrevious());
        btnPauseUnpause.setOnAction(_ -> togglePlay());
        initListenerFieldSearch();

        Platform.runLater(() -> {
            bindSceneCleanup();

            keyPressedHandler = event -> {
                if (event.getTarget() instanceof TextInputControl textInput
                        && textInput.getStyleClass().contains("hotkey-field")) {
                    return;
                }
                boolean textInputTarget = event.getTarget() instanceof TextInputControl;
                if (textInputTarget
                        && !event.isControlDown() && !event.isAltDown() && !event.isShiftDown()) {
                    return;
                }
                if (event.getCode() == KeyCode.SPACE
                        && !event.isControlDown() && !event.isAltDown() && !event.isShiftDown()) {
                    executeHotkey(AppSettings.HotkeyAction.PLAY_PAUSE);
                    event.consume();
                    return;
                }
                for (Map.Entry<AppSettings.HotkeyAction, AppSettings.HotkeyBinding> entry
                        : appSettings.hotkeys().entrySet()) {
                    if (!globalHotkeyManager.isRegistered(entry.getKey())
                            && entry.getValue().matches(event)) {
                        executeHotkey(entry.getKey());
                        event.consume();
                        break;
                    }
                }

            };

            mainStackPane.getScene().addEventFilter(KeyEvent.KEY_PRESSED, keyPressedHandler);
        });
    }

    public void setAppScene(Scene appScene) {
        this.appScene = appScene;
    }

    public void setAppSettings(AppSettings appSettings) {
        this.appSettings = appSettings;
        volumeMusic.setValue(appSettings.volume());
        if (!settingsOpen) {
            globalHotkeyManager.register(appSettings, this::executeGlobalHotkey);
        }
    }

    private void setWidgetDisplaySettings(AppSettings.WidgetDisplaySettings widgetDisplay) {
        appSettings = new AppSettings(
                appSettings.folderRandom(), appSettings.hotkeys(), appSettings.volume(), widgetDisplay);
    }

    private void executeGlobalHotkey(AppSettings.HotkeyAction action) {
        if (appScene.getWindow() != null && appScene.getWindow().isFocused()
                && appScene.getFocusOwner() instanceof TextInputControl textInput
                && textInput.getStyleClass().contains("hotkey-field")) {
            return;
        }
        executeHotkey(action);
    }

    @FXML
    private void openSettings() {
        if (!ensureSettingsPageLoaded()) {
            return;
        }

        globalHotkeyManager.close();
        settingsOpen = true;
        appScene.setRoot(settingsPage);
    }

    private boolean ensureSettingsPageLoaded() {
        if (settingsPage == null) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/settings.fxml"));
                settingsPage = loader.load();
                settingsController = loader.getController();
                settingsController.setCallbacks(
                        this::closeSettings,
                        this::reloadMusicLibrary,
                        this::showFavorites,
                        this::updateFolderFilters,
                        this::setAppSettings,
                        this::setWidgetDisplaySettings,
                        (Stage) appScene.getWindow(),
                        appSettings,
                        currentSong,
                        currentTrackPosition,
                        currentTrackDuration,
                        volumeMusic.getValue());
            } catch (IOException e) {
                ErrorLogger.logError(218, "Failed to load settings page", e);
                return false;
            }
        }
        return true;
    }

    private void closeSettings() {
        appScene.setRoot(mainStackPane);
        settingsOpen = false;
        globalHotkeyManager.register(appSettings, this::executeGlobalHotkey);
    }

    @FXML
    void btnFolder(ActionEvent event) {
        if (favoritesView) {
            favoritesView = false;
            trackSearchEngine.setFavoritesView(false);
            updateFolderButton(false);
            setActivePlaylist(scannedMusicData);
            return;
        }

        Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
        File selectedFolder = FolderMusic.choiserFile(stage);
        if (selectedFolder == null) {
            return;
        }
        try {
            String folderPath = selectedFolder.toPath().toAbsolutePath().normalize().toString();
            LibraryStore.addMusicFolder(folderPath);
            if (activeFilters.configured() && !activeFilters.folders().contains(folderPath)) {
                List<String> includedFolders = new ArrayList<>(activeFilters.folders());
                includedFolders.add(folderPath);
                activeFilters = new LibraryStore.FilterSettings(
                        true, includedFolders, "", "");
                LibraryStore.saveFilterSettings(activeFilters);
                trackSearchEngine.setActiveFilters(activeFilters);
            }
            reloadMusicLibrary();
            boolean foundTracks = scannedMusicData.stream().anyMatch(path ->
                    Path.of(path).startsWith(Path.of(folderPath)));
            if (!foundTracks) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION,
                        "The folder was added, but no MP3 files were found in it or its subfolders.");
                alert.initOwner(stage);
                alert.setTitle("Music folder added");
                alert.setHeaderText(null);
                alert.showAndWait();
            }
        } catch (IOException e) {
            ErrorLogger.logError(301, "Could not add music folder", e);
            showLibraryError(e);
        }
    }

    private void reloadMusicLibrary() {
        try {
            LinkedHashSet<String> paths = new LinkedHashSet<>();
            for (String folderPath : LibraryStore.getMusicFolders()) {
                File folder = Path.of(folderPath).toFile();
                if (!folder.isDirectory()) {
                    ErrorLogger.log(203, ErrorLogger.Level.WARN, "Music folder is unavailable: " + folderPath);
                    continue;
                }
                for (String path : FolderMusic.getMusicPaths(folder)) {
                    paths.add(Path.of(path).toAbsolutePath().normalize().toString());
                }
            }
            scannedMusicData = new ArrayList<>(paths);
            if (favoritesView) {
                showFavoritesPlaylist();
            } else {
                setActivePlaylist(scannedMusicData);
            }
        } catch (IOException | RuntimeException e) {
            ErrorLogger.logError(302, "Could not read music library", e);
            showLibraryError(e);
        }
    }

    private void showLibraryError(Exception e) {
        new Alert(Alert.AlertType.ERROR, "Could not update the music library:\n" + e.getMessage()).showAndWait();
    }

    private void showFavorites() {
        appScene.setRoot(mainStackPane);
        favoritesView = true;
        trackSearchEngine.setFavoritesView(true);
        updateFolderButton(true);
        showFavoritesPlaylist();
    }

    private void updateFolderButton(boolean showingFavorites) {
        btnFolderButton.setText(showingFavorites ? "Back to library" : "Add music folder");
        btnFolderButton.setTooltip(new Tooltip(showingFavorites
                ? "Return to the music library"
                : "Add a music folder to your library"));
    }

    private void showFavoritesPlaylist() {
        try {
            favoritePaths.clear();
            favoritePaths.addAll(LibraryStore.getFavorites());
            setActivePlaylist(new ArrayList<>(favoritePaths));
        } catch (IOException e) {
            ErrorLogger.logError(303, "Could not load favorites", e);
            showLibraryError(e);
        }
    }

    private void setActivePlaylist(List<String> paths) {
        disposeCurrentPlayer();
        listView.getSelectionModel().clearSelection();
        trackNavigator.clear(null);
        currentSong = null;
        internalSelectionChange = false;
        musicData = new ArrayList<>(paths);
        reloadSongsFromMusicData();
    }

    private void toggleFavorite(TrackEntry track) {
        try {
            if (favoritePaths.contains(track.path())) {
                LibraryStore.removeFavorite(track.path());
                favoritePaths.remove(track.path());
            } else {
                LibraryStore.addFavorite(track.path());
                favoritePaths.add(track.path());
            }
            if (favoritesView) {
                showFavoritesPlaylist();
            } else {
                listView.refresh();
            }
        } catch (IOException e) {
            ErrorLogger.logError(304, "Could not update favorites", e);
            showLibraryError(e);
        }
    }

    public void changeVolume() {
        double volume = Math.round(volumeMusic.getValue() * 100.0) / 100.0;
        volumeMusic.setValue(volume);
        try {
            AppSettingsStore.saveVolume(volume);
            appSettings = new AppSettings(
                    appSettings.folderRandom(), appSettings.hotkeys(), volume, appSettings.widgetDisplay());
        } catch (IOException e) {
            ErrorLogger.logError(219, "Could not save volume setting", e);
            new Alert(Alert.AlertType.ERROR, "Could not save volume setting:\n" + e.getMessage()).showAndWait();
        }
    }

    private void initListenerFieldSearch() {
        fieldSearch.textProperty().addListener((_, _, newValue)
                -> applyListPredicate(newValue));
    }

    private void applyListPredicate(String searchText) {
        updatingSearchFilter = true;
        try {
            trackSearchEngine.apply(searchText);
            if (currentSong != null && filteredSongs.contains(currentSong)) {
                listView.getSelectionModel().select(currentSong);
            } else {
                listView.getSelectionModel().clearSelection();
            }
        } finally {
            updatingSearchFilter = false;
        }
    }

    private void updateFolderFilters(LibraryStore.FilterSettings filters) {
        activeFilters = filters;
        trackSearchEngine.setActiveFilters(filters);
        applyListPredicate(fieldSearch.getText());
    }

    private void executeHotkey(AppSettings.HotkeyAction action) {
        switch (action) {
            case PLAY_PAUSE     -> togglePlay();
            case NEXT_TRACK     -> playNext();
            case PREVIOUS_TRACK -> playPrevious();
            case SHUFFLE        -> btnRandomMusic.setSelected(!btnRandomMusic.isSelected());
            case REPEAT         -> btnRepeatMusic.setSelected(!btnRepeatMusic.isSelected());
            case CURRENT_TRACK  -> scrollToCurrentTrack();
            case WIDGET_TOGGLE  -> toggleDesktopWidget();
            case VOLUME_UP      -> changeVolumeBy(5);
            case VOLUME_DOWN    -> changeVolumeBy(-5);
            case SEEK_FORWARD   -> seekBy(5);
            case SEEK_BACKWARD  -> seekBy(-5);
        }
    }

    private void toggleDesktopWidget() {
        if (ensureSettingsPageLoaded()) {
            settingsController.toggleWidgetFromHotkey();
        }
    }

    private void changeVolumeBy(double change) {
        volumeMusic.setValue(Math.clamp(volumeMusic.getValue() + change, volumeMusic.getMin(), volumeMusic.getMax()));
        changeVolume();
    }

    private void seekBy(double seconds) {
        MediaPlayer current = currentPlayer;
        if (current == null || current.getStatus() == MediaPlayer.Status.UNKNOWN) {
            return;
        }
        double newValue = Math.clamp(timeLineMusic.getValue() + seconds, timeLineMusic.getMin(), timeLineMusic.getMax());
        timeLineMusic.setValue(newValue);
        current.seek(Duration.seconds(newValue));
    }

    @FXML
    private void scrollToCurrentTrack() {
        if (currentSong == null) {
            return;
        }
        if (!filteredSongs.contains(currentSong) && !fieldSearch.getText().isBlank()) {
            fieldSearch.clear();
        }
        Platform.runLater(() -> {
            int index = filteredSongs.indexOf(currentSong);
            if (index >= 0) {
                listView.getSelectionModel().select(currentSong);
                listView.scrollTo(index);
            }
        });
    }

    private void initListenerVolumeMusic() {
        volumeMusic.valueProperty().addListener((_, _, newVal) -> {
            MediaPlayer current = currentPlayer;
            if (current != null && current.getStatus() != MediaPlayer.Status.UNKNOWN) {
                current.setVolume(toMediaGain(newVal.doubleValue()));
            }
            if (settingsController != null) {
                settingsController.updateWidgetVolume(newVal.doubleValue());
            }
        });
    }

    private static double toMediaGain(double sliderValue) {
        double normalized = Math.clamp(sliderValue / VOLUME_SLIDER_MAX, 0.0, 1.0);
        return MAX_MEDIA_GAIN * Math.pow(normalized, 0.65);
    }

    private void initListenerListView() {
        listView.getSelectionModel().selectedItemProperty().addListener((_, _, selectedSong) -> {
            if (updatingSearchFilter || selectedSong == null || selectedSong.name().isBlank()) {
                return;
            }

            if (currentSong != null && !currentSong.equals(selectedSong) && !internalSelectionChange) {
                trackNavigator.rememberCurrentTrack(false);
            }

            disposeCurrentPlayer();

            String path = selectedSong.path();
            if (!selectedSong.isAvailable()) {
                ErrorLogger.log(305, ErrorLogger.Level.WARN, "Cannot play missing favorite: " + path);
                return;
            }

            MediaPlayer newPlayer = MusicPlayer.createPlayer(path);
            if (newPlayer == null) {
                ErrorLogger.log(216, ErrorLogger.Level.WARN, " MediaPlayer is null for path: " + path);
                return;
            }

            currentSong = selectedSong;
            trackNavigator.setCurrentSong(selectedSong);
            internalSelectionChange = false;
            currentTrackPosition = 0;
            currentTrackDuration = 0;
            onTrackChanged(selectedSong);

            currentPlayer = newPlayer;
            newPlayer.setVolume(toMediaGain(volumeMusic.getValue()));

            iconPlayPause.setContent(ICON_PAUSE);

            newPlayer.setOnReady(() -> {
                timeLineMusic.setMax(newPlayer.getTotalDuration().toSeconds());
                labelTimeEnd.setText(MusicPlayer.formatTimeForEndLabel(newPlayer.getTotalDuration()));
                currentTrackDuration = newPlayer.getTotalDuration().toSeconds();
                if (settingsController != null) {
                    settingsController.updateWidgetPlaybackPosition(
                            currentTrackPosition, currentTrackDuration);
                }
                newPlayer.play();
            });

            currentTimeListener = (_, _, newTime) -> {
                currentTrackPosition = newTime.toSeconds();
                if (!timeLineMusic.isValueChanging()) {
                    timeLineMusic.setValue(newTime.toSeconds());
                }
                labelTimeStart.setText(
                        MusicPlayer.formatTimeForStartLabel(newTime, newPlayer.getTotalDuration())
                );
                if (settingsController != null) {
                    settingsController.updateWidgetPlaybackPosition(
                            currentTrackPosition, currentTrackDuration);
                }
            };
            newPlayer.currentTimeProperty().addListener(currentTimeListener);

            newPlayer.setOnEndOfMedia(() -> Platform.runLater(() -> {
                if (trackEndDelay != null) {
                    trackEndDelay.stop();
                }

                trackEndDelay = new PauseTransition(Duration.seconds(1));
                trackEndDelay.setOnFinished(_ -> handleTrackEnd(newPlayer));
                trackEndDelay.play();
            }));

            newPlayer.setOnError(() -> ErrorLogger.log(217, ErrorLogger.Level.WARN, " MediaPlayer error: " + newPlayer.getError()));
        });
    }

    private void onTrackChanged(TrackEntry track) {
        if (settingsController != null) {
            settingsController.updateWidgetTrack(track);
        }
    }

    private void reInitialize() {
        btnPauseUnpause.setFocusTraversable(false);
        btnNextMusic.setFocusTraversable(false);
        btnPreviousMusic.setFocusTraversable(false);
        btnRepeatMusic.setFocusTraversable(false);
        btnRandomMusic.setFocusTraversable(false);
        btnCurrentTrack.setFocusTraversable(false);
        listView.setFocusTraversable(false);

        btnRepeatMusic.setSelected(false);
        btnRandomMusic.setSelected(false);

        labelTimeStart.setText("00:00");
        labelTimeEnd.setText("00:00");

        trackNavigator.clear(null);
        currentSong = null;
        currentTrackPosition = 0;
        currentTrackDuration = 0;
        internalSelectionChange = false;

        try {
            favoritePaths.clear();
            favoritePaths.addAll(LibraryStore.getFavorites());
            activeFilters = LibraryStore.getFilterSettings();
            trackSearchEngine.setActiveFilters(activeFilters);
            List<String> folders = LibraryStore.getMusicFolders();
            if (folders.isEmpty()) {
                File defaultFolder = Path.of(System.getProperty("user.home"), "Music").toFile();
                if (defaultFolder.isDirectory()) {
                    LibraryStore.addMusicFolder(defaultFolder.getPath());
                }
            }
        } catch (IOException e) {
            ErrorLogger.logError(306, "Could not load music library settings", e);
            showLibraryError(e);
            activeFilters = new LibraryStore.FilterSettings(false, List.of(), "", "");
            trackSearchEngine.setActiveFilters(activeFilters);
        }
        reloadMusicLibrary();
    }

    private void reloadSongsFromMusicData() {
        masterSongs.clear();

        for (String path : musicData) {
            if (path == null) {
                continue;
            }

            masterSongs.add(new TrackEntry(path));
        }
        applyListPredicate(fieldSearch.getText());
    }

    private void removeMissingFavorite(TrackEntry track) {
        if (track.isAvailable()) {
            return;
        }
        try {
            LibraryStore.removeFavorite(track.path());
            favoritePaths.remove(track.path());
            showFavoritesPlaylist();
        } catch (IOException e) {
            ErrorLogger.logError(307, "Could not remove missing favorite", e);
            showLibraryError(e);
        }
    }

    private void playNext() {
        trackNavigator.playNext();
    }

    private void playPrevious() {
        trackNavigator.playPrevious();
    }

    private void handleTrackEnd(MediaPlayer player) {
        trackNavigator.handleTrackEnd(player);
    }

    private void togglePlay() {
        MediaPlayer player = currentPlayer;
        if (player != null) {
            if (player.getStatus() == MediaPlayer.Status.PLAYING) {
                currentPlayer.pause();
                iconPlayPause.setContent(ICON_PLAY);
            } else {
                currentPlayer.play();
                iconPlayPause.setContent(ICON_PAUSE);
            }
        }
    }

    private void setupTimelineBehavior() {
        timeLineMusic.valueChangingProperty().addListener((_, _, isChanging) -> {
            if (Boolean.FALSE.equals(isChanging)) {
                MediaPlayer current = currentPlayer;
                if (current != null && current.getStatus() != MediaPlayer.Status.UNKNOWN) {
                    current.seek(Duration.seconds(timeLineMusic.getValue()));
                }
            }
        });

        timeLineMusic.setOnMousePressed(event -> {
            MediaPlayer current = currentPlayer;
            if (current != null && current.getStatus() != MediaPlayer.Status.UNKNOWN) {
                double min = timeLineMusic.getMin();
                double max = timeLineMusic.getMax();
                double newValue = min + (max - min) * (event.getX() / timeLineMusic.getWidth());
                newValue = Math.clamp(newValue, min, max);

                timeLineMusic.setValue(newValue);
                current.seek(Duration.seconds(newValue));
            }
        });
    }

    private void disposeCurrentPlayer() {
        if (trackEndDelay != null) {
            trackEndDelay.stop();
            trackEndDelay.setOnFinished(null);
            trackEndDelay = null;
        }

        if (currentPlayer == null) {
            return;
        }

        if (currentTimeListener != null) {
            currentPlayer.currentTimeProperty().removeListener(currentTimeListener);
            currentTimeListener = null;
        }

        currentPlayer.setOnReady(null);
        currentPlayer.setOnEndOfMedia(null);
        currentPlayer.setOnError(null);
        currentPlayer.stop();
        currentPlayer.dispose();
        currentPlayer = null;
        timeLineMusic.setValue(0);
        labelTimeStart.setText("00:00");
        labelTimeEnd.setText("00:00");
    }

    private void bindSceneCleanup() {
        if (cleanupBound || mainStackPane.getScene() == null || mainStackPane.getScene().getWindow() == null) {
            return;
        }

        cleanupBound = true;
        Stage stage = (Stage) mainStackPane.getScene().getWindow();
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, _ -> {
            if (keyPressedHandler != null && mainStackPane.getScene() != null) {
                mainStackPane.getScene().removeEventFilter(KeyEvent.KEY_PRESSED, keyPressedHandler);
                keyPressedHandler = null;
            }
            globalHotkeyManager.close();
            disposeCurrentPlayer();
        });
    }

    @FXML
    private void reloadMusic() {
        reloadMusicLibrary();
    }

    public TrackEntry getCurrentSong() {
        return currentSong;
    }
}
