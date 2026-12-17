package pl.marcinchwedczuk.javaaudio.gui.launcher;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.TilePane;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Objects;

/**
 * View (FXML code-behind) of the launcher.
 * <p>
 * Renders the ViewModel's items as icon tiles and translates mouse and
 * keyboard input into ViewModel commands. Holds no application state.
 */
public class LauncherView {
    public static LauncherView showOn(Stage window, LauncherViewModel viewModel) {
        try {
            FXMLLoader loader = new FXMLLoader(LauncherView.class.getResource("LauncherView.fxml"));
            loader.setControllerFactory(type -> new LauncherView(viewModel));

            Scene scene = new Scene(loader.load());
            LauncherView view = loader.getController();

            window.setTitle("Java Audio");
            window.setScene(scene);
            window.show();
            view.tiles.requestFocus();

            return view;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private final LauncherViewModel viewModel;

    @FXML private ScrollPane scrollPane;
    @FXML private TilePane tiles;
    @FXML private Label statusLabel;

    public LauncherView(LauncherViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    @FXML
    private void initialize() {
        for (ToolItemViewModel item : viewModel.items()) {
            ToolIconView tile = new ToolIconView(item);
            tile.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> onTilePressed(tile, e));
            tiles.getChildren().add(tile);
        }

        viewModel.selectedItemProperty().addListener((obs, oldItem, newItem) -> renderSelection());
        renderSelection();

        statusLabel.textProperty().bind(viewModel.statusTextProperty());

        // Clicking on the empty area clears the selection
        // (clicks on tiles are consumed and never get here).
        scrollPane.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            tiles.requestFocus();
            viewModel.setSelectedItem(null);
        });

        tiles.addEventHandler(KeyEvent.KEY_PRESSED, this::onKeyPressed);
    }

    private void onTilePressed(ToolIconView tile, MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY) return;

        tiles.requestFocus();
        viewModel.setSelectedItem(tile.item());
        if (e.getClickCount() == 2) {
            viewModel.openSelected();
        }
        e.consume();
    }

    private void onKeyPressed(KeyEvent e) {
        switch (e.getCode()) {
            case LEFT -> viewModel.moveSelection(-1);
            case RIGHT -> viewModel.moveSelection(+1);
            case UP -> viewModel.moveSelection(-columnCount());
            case DOWN -> viewModel.moveSelection(+columnCount());
            case HOME -> viewModel.selectFirst();
            case END -> viewModel.selectLast();
            case ENTER -> viewModel.openSelected();
            default -> { return; }
        }
        e.consume();
    }

    /** Number of tiles in the first row of the current layout. */
    private int columnCount() {
        var children = tiles.getChildren();
        if (children.isEmpty()) return 1;

        double firstRowY = children.getFirst().getLayoutY();
        return (int) Math.max(1, children.stream()
                .filter(n -> n.getLayoutY() == firstRowY)
                .count());
    }

    private void renderSelection() {
        ToolItemViewModel selected = viewModel.getSelectedItem();
        for (Node node : tiles.getChildren()) {
            ToolIconView tile = (ToolIconView) node;
            tile.setSelected(tile.item() == selected);
        }
    }

    @FXML
    private void openSelected() {
        viewModel.openSelected();
    }

    @FXML
    private void exit() {
        tiles.getScene().getWindow().hide();
    }
}
