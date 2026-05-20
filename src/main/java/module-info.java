module org.openjfx.javafx_archetype_sinple {
    requires javafx.controls;

    // Add these lines to allow access to your Maven dependencies:
    requires org.apache.pdfbox;
    requires org.jsoup;
    requires java.desktop; // Sometimes needed for awt/file choosers

    exports org.openjfx.javafx_archetype_sinple;
}