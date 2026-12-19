package yourmusic.search;

import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import yourmusic.domain.model.TrackEntry;
import yourmusic.data.LibraryStore;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

final public class TrackSearchEngine {
    private static final Pattern SEARCH_WORD_SEPARATOR = Pattern.compile("[^\\p{L}\\p{N}]+");

    private final ObservableList<TrackEntry> masterSongs;
    private final FilteredList<TrackEntry> filteredSongs;
    private final ListView<TrackEntry> listView;
    private final TextField fieldSearch;

    private LibraryStore.FilterSettings activeFilters = new LibraryStore.FilterSettings(false, List.of(), "", "");
    private boolean favoritesView;

    public TrackSearchEngine(
            ObservableList<TrackEntry> masterSongs,
            FilteredList<TrackEntry> filteredSongs,
            ListView<TrackEntry> listView,
            TextField fieldSearch) {
        this.masterSongs = masterSongs;
        this.filteredSongs = filteredSongs;
        this.listView = listView;
        this.fieldSearch = fieldSearch;
    }

    public void setActiveFilters(LibraryStore.FilterSettings filters) {
        activeFilters = filters;
    }

    public void setFavoritesView(boolean favoritesView) {
        this.favoritesView = favoritesView;
    }

    public void apply(String searchText) {
        String query = searchText == null ? "" : searchText.trim();
        List<TrackEntry> candidates = masterSongs.stream()
                .filter(this::matchesActiveFilters)
                .toList();

        Pattern searchPattern = compileSearchPattern(query);
        List<TrackEntry> matches;
        if (searchPattern != null) {
            matches = candidates.stream()
                    .filter(track -> searchPattern.matcher(track.name()).find())
                    .toList();
        } else {
            String normalizedQuery = query.toLowerCase(Locale.ROOT);
            matches = candidates.stream()
                    .filter(track -> normalizedQuery.isEmpty()
                            || track.name().toLowerCase(Locale.ROOT).startsWith(normalizedQuery))
                    .toList();

            if (!normalizedQuery.isEmpty() && matches.isEmpty()) {
                String[] tokens = SEARCH_WORD_SEPARATOR.split(normalizedQuery);
                int firstFallbackToken = tokens.length == 1 ? 0 : 1;
                for (int i = firstFallbackToken; i < tokens.length; i++) {
                    String token = tokens[i];
                    if (token.isBlank()) {
                        continue;
                    }
                    List<TrackEntry> tokenMatches = candidates.stream()
                            .filter(track -> containsWordStartingWith(track.name(), token))
                            .toList();
                    if (!tokenMatches.isEmpty()) {
                        matches = tokenMatches;
                        break;
                    }
                }
            }
        }
        filteredSongs.setPredicate(matches::contains);
        listView.refresh();
    }

    boolean isSelected(TrackEntry track) {
        return filteredSongs.contains(track);
    }

    String query() {
        return fieldSearch.getText();
    }

    private boolean matchesActiveFilters(TrackEntry track) {
        return isInSelectedFolders(track);
    }

    private boolean isInSelectedFolders(TrackEntry track) {
        if (favoritesView || !activeFilters.configured()) {
            return true;
        }
        for (String folder : activeFilters.folders()) {
            if (Path.of(track.path()).toAbsolutePath().normalize()
                    .startsWith(Path.of(folder).toAbsolutePath().normalize())) {
                return true;
            }
        }
        return false;
    }

    private static Pattern compileSearchPattern(String query) {
        if (query.isEmpty()
                || query.chars().noneMatch(character -> "\\.^$|?*+()[]{}".indexOf(character) >= 0)) {
            return null;
        }
        try {
            return Pattern.compile(query, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        } catch (PatternSyntaxException ignored) {
            return null;
        }
    }

    private static boolean containsWordStartingWith(String trackName, String queryToken) {
        return SEARCH_WORD_SEPARATOR
                .splitAsStream(trackName.toLowerCase(Locale.ROOT))
                .anyMatch(word -> word.startsWith(queryToken));
    }
}
