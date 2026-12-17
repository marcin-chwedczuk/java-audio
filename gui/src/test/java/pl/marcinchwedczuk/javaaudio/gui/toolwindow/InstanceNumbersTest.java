package pl.marcinchwedczuk.javaaudio.gui.toolwindow;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InstanceNumbersTest {
    private final InstanceNumbers numbers = new InstanceNumbers();

    @Test
    void numbers_are_assigned_per_tool() {
        assertThat(numbers.acquire("a")).isEqualTo(1);
        assertThat(numbers.acquire("a")).isEqualTo(2);
        assertThat(numbers.acquire("b")).isEqualTo(1);
    }

    @Test
    void smallest_released_number_is_reused() {
        numbers.acquire("a");
        numbers.acquire("a");
        numbers.acquire("a");

        numbers.release("a", 2);
        numbers.release("a", 1);

        assertThat(numbers.acquire("a")).isEqualTo(1);
        assertThat(numbers.acquire("a")).isEqualTo(2);
        assertThat(numbers.acquire("a")).isEqualTo(4);
    }

    @Test
    void first_instance_has_no_number_in_title() {
        assertThat(InstanceNumbers.windowTitle("Tool", 1)).isEqualTo("Tool");
        assertThat(InstanceNumbers.windowTitle("Tool", 2)).isEqualTo("Tool #2");
    }
}
