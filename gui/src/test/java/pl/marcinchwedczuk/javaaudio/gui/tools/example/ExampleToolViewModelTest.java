package pl.marcinchwedczuk.javaaudio.gui.tools.example;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExampleToolViewModelTest {
    private final ExampleToolViewModel viewModel = new ExampleToolViewModel();

    @Test
    void initial_message() {
        assertThat(viewModel.getMessage()).isEqualTo("Press OK");
    }

    @Test
    void ok_counts_presses() {
        viewModel.ok();
        viewModel.ok();

        assertThat(viewModel.getMessage()).isEqualTo("OK pressed 2 time(s)");
    }
}
