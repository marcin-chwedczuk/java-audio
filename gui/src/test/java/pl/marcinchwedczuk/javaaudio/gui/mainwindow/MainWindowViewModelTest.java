package pl.marcinchwedczuk.javaaudio.gui.mainwindow;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MainWindowViewModelTest {
    private final MainWindowViewModel viewModel = new MainWindowViewModel();

    @Test
    void initial_message_is_quoted_greeting() {
        assertThat(viewModel.getMessage())
                .isEqualTo("'Hello, world!'");
    }

    @Test
    void click_changes_message() {
        viewModel.click();

        assertThat(viewModel.messageProperty().get())
                .isEqualTo("Clicked!!!");
    }
}
