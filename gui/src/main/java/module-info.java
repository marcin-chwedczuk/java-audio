module pl.marcinchwedczuk.javaaudio.gui {
    requires pl.marcinchwedczuk.javaaudio.domain;

    requires javafx.controls;
    requires javafx.fxml;

    exports pl.marcinchwedczuk.javaaudio.gui;
    exports pl.marcinchwedczuk.javaaudio.gui.mvvm;
    exports pl.marcinchwedczuk.javaaudio.gui.components;
    exports pl.marcinchwedczuk.javaaudio.gui.toolwindow;
    exports pl.marcinchwedczuk.javaaudio.gui.launcher;
    exports pl.marcinchwedczuk.javaaudio.gui.tools.example;
    exports pl.marcinchwedczuk.javaaudio.gui.tools.tonegen;
    exports pl.marcinchwedczuk.javaaudio.gui.tools.hearing;
    exports pl.marcinchwedczuk.javaaudio.gui.tools.spectrum;
    exports pl.marcinchwedczuk.javaaudio.gui.tools.pitch;
    exports pl.marcinchwedczuk.javaaudio.gui.tools.scope;

    // Allow FXMLLoader to instantiate views and inject @FXML private fields.
    opens pl.marcinchwedczuk.javaaudio.gui.launcher to javafx.fxml;
    opens pl.marcinchwedczuk.javaaudio.gui.tools.example to javafx.fxml;
    opens pl.marcinchwedczuk.javaaudio.gui.tools.tonegen to javafx.fxml;
    opens pl.marcinchwedczuk.javaaudio.gui.tools.hearing to javafx.fxml;
    opens pl.marcinchwedczuk.javaaudio.gui.tools.spectrum to javafx.fxml;
    opens pl.marcinchwedczuk.javaaudio.gui.tools.pitch to javafx.fxml;
    opens pl.marcinchwedczuk.javaaudio.gui.tools.scope to javafx.fxml;
}
