package pl.marcinchwedczuk.javaaudio.gui;

import javafx.application.Application;
import javafx.stage.Stage;
import pl.marcinchwedczuk.javaaudio.gui.launcher.LauncherView;
import pl.marcinchwedczuk.javaaudio.gui.launcher.LauncherViewModel;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolRegistry;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolWindowManager;
import pl.marcinchwedczuk.javaaudio.gui.tools.example.ExampleTool;

import java.util.List;

/**
 * JavaFX App and composition root: creates services and wires them together.
 */
public class App extends Application {
    private final ToolWindowManager windowManager = new ToolWindowManager();

    @Override
    public void start(Stage stage) {
        var registry = new ToolRegistry(List.of(
                ExampleTool.DESCRIPTOR
        ));

        var launcherViewModel = new LauncherViewModel(registry, windowManager::open);
        LauncherView.showOn(stage, launcherViewModel);

        // Closing the launcher closes all tool windows. With no windows left,
        // JavaFX exits the application (Platform.implicitExit is true by default).
        stage.setOnHidden(e -> windowManager.closeAll());
    }

    @Override
    public void stop() {
        // Called on Platform.exit() (also on Cmd+Q on macOS):
        // closing the windows also closes their ViewModels.
        windowManager.closeAll();
    }

    public static void main(String[] args) {
        launch();
    }
}
