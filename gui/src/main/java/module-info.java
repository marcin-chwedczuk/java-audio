module pl.marcinchwedczuk.javaaudio.gui {
    requires pl.marcinchwedczuk.javaaudio.domain;

    requires javafx.controls;
    requires javafx.fxml;

    exports pl.marcinchwedczuk.javaaudio.gui;
    exports pl.marcinchwedczuk.javaaudio.gui.mainwindow;

    // Allow @FXML injection to private fields.
    opens pl.marcinchwedczuk.javaaudio.gui.mainwindow;
}