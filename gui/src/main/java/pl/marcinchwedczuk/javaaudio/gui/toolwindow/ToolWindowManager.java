package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Opens each tool in its own, independent window and keeps track of them.
 * <p>
 * Every call to {@link #open(ToolDescriptor)} creates a new View + ViewModel,
 * so the same tool can run in several windows at once. When a window is closed
 * its ViewModel is closed too, releasing any resources it holds.
 */
public class ToolWindowManager {
    private final ToolContext context;
    private final InstanceNumbers instanceNumbers = new InstanceNumbers();
    private final List<Stage> openWindows = new ArrayList<>();

    public ToolWindowManager(ToolContext context) {
        this.context = Objects.requireNonNull(context);
    }

    public Stage open(ToolDescriptor tool) {
        ToolInstance instance = tool.factory().create(context);
        int number = instanceNumbers.acquire(tool.id());

        Stage stage = new Stage();
        stage.setTitle(InstanceNumbers.windowTitle(tool.displayName(), number));
        stage.getIcons().add(new Image(tool.icon().toExternalForm()));
        stage.setScene(new Scene(instance.root()));

        stage.setOnHidden(event -> {
            openWindows.remove(stage);
            instanceNumbers.release(tool.id(), number);
            instance.viewModel().close();
        });

        openWindows.add(stage);
        stage.show();
        return stage;
    }

    public void closeAll() {
        List.copyOf(openWindows).forEach(Stage::close);
    }

    public int openWindowCount() {
        return openWindows.size();
    }
}
