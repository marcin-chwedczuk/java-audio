package pl.marcinchwedczuk.javaaudio.gui.launcher;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolDescriptor;
import pl.marcinchwedczuk.javaaudio.gui.toolwindow.ToolRegistry;

import java.net.MalformedURLException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LauncherViewModelTest {
    private final ToolDescriptor toolA = tool("a");
    private final ToolDescriptor toolB = tool("b");
    private final ToolDescriptor toolC = tool("c");

    private final List<ToolDescriptor> opened = new ArrayList<>();
    private final LauncherViewModel viewModel = new LauncherViewModel(
            new ToolRegistry(List.of(toolA, toolB, toolC)), opened::add);

    @Test
    void exposes_one_item_per_registered_tool() {
        assertThat(viewModel.items())
                .extracting(ToolItemViewModel::tool)
                .containsExactly(toolA, toolB, toolC);
    }

    @Test
    void status_shows_tool_count_when_nothing_selected() {
        assertThat(viewModel.getStatusText()).isEqualTo("3 tool(s)");
    }

    @Test
    void status_shows_description_of_selected_tool() {
        viewModel.setSelectedItem(viewModel.items().get(1));

        assertThat(viewModel.getStatusText()).isEqualTo("Description of b");
    }

    @Test
    void move_selection_selects_first_item_when_nothing_selected() {
        viewModel.moveSelection(+1);

        assertThat(viewModel.getSelectedItem().tool()).isEqualTo(toolA);
    }

    @Test
    void move_selection_moves_and_clamps_at_bounds() {
        viewModel.selectFirst();

        viewModel.moveSelection(+1);
        assertThat(viewModel.getSelectedItem().tool()).isEqualTo(toolB);

        viewModel.moveSelection(+10);
        assertThat(viewModel.getSelectedItem().tool()).isEqualTo(toolC);

        viewModel.moveSelection(-10);
        assertThat(viewModel.getSelectedItem().tool()).isEqualTo(toolA);
    }

    @Test
    void open_selected_opens_selected_tool_each_time() {
        viewModel.selectLast();

        viewModel.openSelected();
        viewModel.openSelected();

        assertThat(opened).containsExactly(toolC, toolC);
    }

    @Test
    void open_selected_does_nothing_without_selection() {
        viewModel.openSelected();

        assertThat(opened).isEmpty();
    }

    private static ToolDescriptor tool(String id) {
        try {
            return new ToolDescriptor(id, "Tool " + id, "Description of " + id,
                    URI.create("file:/" + id + ".png").toURL(),
                    context -> { throw new UnsupportedOperationException(); });
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }
    }
}
