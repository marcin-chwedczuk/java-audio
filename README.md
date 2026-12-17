# Java Audio

![Build Status](https://github.com/marcin-chwedczuk/java-audio/actions/workflows/ci.yaml/badge.svg)

* JDK 25 and JavaFX 27, with Java modules (JPMS) support
* MVVM architecture in the GUI:
  * **View** - `*View.fxml` + `*View.java` code-behind; only binds controls to the ViewModel and forwards user actions
  * **ViewModel** - `*ViewModel.java`; UI state as JavaFX properties plus commands, no `javafx.scene` dependencies, unit-testable without the FX toolkit
  * **Model** - the `domain` module
* Multi-module Maven project by default
* Sass used instead of CSS
* assertJ and JUnit 6 used for unit testing
* TestFX used for integration testing
* Example GitHub action that builds the project and runs integration tests in headless mode

### Tools
* **Tone Generator** - draw a single wave cycle (or start from a sine/square/triangle/sawtooth preset),
  choose interpolation (Step, Linear, Smooth = monotone cubic that never overshoots the points),
  and play it at 20 Hz - 20 kHz on any output device. Several generators can run at once.

* **Hearing Tester** - pure-tone audiogram (quick: 6 frequencies, full: 250 Hz - 16 kHz) for each ear,
  using the clinical "down 10 dB / up 5 dB" method with silent catch trials, and a frequency-range test
  that finds your highest audible frequency (up to 22 kHz). Results are in dBFS: relative to your
  headphones and volume setting, not a medical test. For tones above 20 kHz, set the output device to
  96 kHz in Audio MIDI Setup.

* **Spectrum Analyzer** - live spectrogram of an input (microphone, line-in): time left to right,
  frequency bottom to top (logarithmic or linear), level as color (classic SDR, inferno, viridis, grayscale).
  Adjustable FFT size (frequency vs. time resolution), dB range and speed; mouse readout of frequency,
  level and time; strongest frequency shown live. Recording starts only after clicking Start
  (macOS asks for microphone permission the first time).

* **Voice Pitch** - meter of your speaking pitch with male / androgynous / female ranges (fixed:
  below 145 Hz, 145-175 Hz, above 175 Hz), pitch in Hz and as a note, a 10-second pitch trace and
  session statistics (median, typical range, time per range). Uses the YIN algorithm, which finds the
  pitch we hear even when the fundamental is weak or missing; unvoiced sounds and short pauses do not
  move the needle.

* **Oscilloscope** - waveform of the left / right input (CH1 / CH2) with a stable edge trigger
  (sub-sample accurate), Auto / Normal mode and Single capture (e.g. the start of a beep), time/div
  and amplitude/div, Auto set, trigger level dragged on the screen, and automatic measurements:
  frequency, period, peak-to-peak, RMS, DC and duty cycle (handy for Arduino PWM / square waves).

### Application structure
The main window (`launcher`) shows a grid of tool icons. Double-click (or select and press Enter)
opens the tool in a new, independent window; the same tool can be opened many times.
Closing the main window closes all tool windows.

To add a new tool:
1. Copy `gui/.../gui/tools/example` to a new package, e.g. `tools/tonegen`.
2. Rename the View, ViewModel, FXML and the `*Tool` class with its `DESCRIPTOR` (unique `id`, name, description, 64x64 PNG icon).
3. Add the `DESCRIPTOR` to the `ToolRegistry` in `App.java`.
4. Add `opens ... to javafx.fxml` (and `exports`) for the new package in `module-info.java`,
   and an `--add-opens` line in `gui/pom.xml` for tests.

### How to run application
```
./mvnw javafx:run -pl gui
```

### How to rebuild `.css` files from `.scss`
```
./mvnw nl.geodienstencentrum.maven:sass-maven-plugin:update-stylesheets -pl gui
```

### How to watch for SCSS changes and regenerate them when they change
```
fswatch --exclude='.*' --include='.*[.]scss$' --print0 . | while read -d "" event; do
    ./mvnw nl.geodienstencentrum.maven:sass-maven-plugin:update-stylesheets -pl gui 
done
```
You need to install `fswatch` command for this to work.

### How to generate `jlink` image
```
./mvnw javafx:jlink -pl gui 
```
You can now send `./gui/target/javaaudio.zip` to your friends :tada:

### How to run integration tests (TestFX)
```
./mvnw verify -Dskip.integration.tests=false -Dskip.unit.tests=true
```

### How to run single integration test
```
./mvnw clean verify -Dskip.integration.tests=false -Dskip.unit.tests=true \
    -pl gui -Dit.test=MainWindowViewIT
```

### How to run integration tests in the headless mode
```
_JAVA_OPTIONS="-Djava.awt.headless=true \
-Dtestfx.robot=glass \
-Dtestfx.headless=true \
-Dprism.order=sw \
-Dprism.verbose=true" ./mvnw verify -Dskip.integration.tests=false -pl gui 
```

On macOS you must allow IntelliJ or the terminal app that you are using,
to "take over your computer":
![macOS settings needed for IT](docs/macOS-it-perm.png)


