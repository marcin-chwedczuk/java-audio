package pl.marcinchwedczuk.javaaudio.gui.launcher;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import pl.marcinchwedczuk.javaaudio.gui.mvvm.ViewModel;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolRegistry;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * ViewModel of the launcher (main window): a grid of tool icons.
 */
public class LauncherViewModel implements ViewModel {
    private final ObservableList<ToolItemViewModel> items;
    private final ObjectProperty<ToolItemViewModel> selectedItem =
            new SimpleObjectProperty<>(this, "selectedItem");
    private final ReadOnlyStringWrapper statusText =
            new ReadOnlyStringWrapper(this, "statusText");

    private final Consumer<ToolDescriptor> openTool;

    /**
     * @param openTool called to open a tool in a new window,
     *                 usually {@code ToolWindowManager::open}.
     */
    public LauncherViewModel(ToolRegistry registry, Consumer<ToolDescriptor> openTool) {
        this.openTool = Objects.requireNonNull(openTool);
        this.items = FXCollections.unmodifiableObservableList(FXCollections.observableArrayList(
                registry.tools().stream().map(ToolItemViewModel::new).toList()));

        statusText.bind(Bindings.createStringBinding(
                () -> selectedItem.get() != null
                        ? selectedItem.get().description()
                        : items.size() + " tool(s)",
                selectedItem));
    }

    public ObservableList<ToolItemViewModel> items() {
        return items;
    }

    public ObjectProperty<ToolItemViewModel> selectedItemProperty() {
        return selectedItem;
    }

    public ToolItemViewModel getSelectedItem() {
        return selectedItem.get();
    }

    public void setSelectedItem(ToolItemViewModel item) {
        selectedItem.set(item);
    }

    public ReadOnlyStringProperty statusTextProperty() {
        return statusText.getReadOnlyProperty();
    }

    public String getStatusText() {
        return statusText.get();
    }

    // --- Commands ---

    /**
     * Moves the selection by {@code delta} items (e.g. -1 = left,
     * +columns = down). Clamps at the first/last item. With nothing
     * selected, selects the first item.
     */
    public void moveSelection(int delta) {
        if (items.isEmpty()) {
            return;
        }
        ToolItemViewModel current = selectedItem.get();
        if (current == null) {
            selectedItem.set(items.getFirst());
            return;
        }
        int index = Math.clamp((long) items.indexOf(current) + delta, 0, items.size() - 1);
        selectedItem.set(items.get(index));
    }

    public void selectFirst() {
        if (!items.isEmpty()) selectedItem.set(items.getFirst());
    }

    public void selectLast() {
        if (!items.isEmpty()) selectedItem.set(items.getLast());
    }

    public void openSelected() {
        ToolItemViewModel current = selectedItem.get();
        if (current != null) {
            openTool.accept(current.tool());
        }
    }
}
