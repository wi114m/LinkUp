module edu.linkup {
    requires javafx.controls;
    requires javafx.fxml;

    requires java.desktop;
    requires javafx.swing;
    requires jakarta.mail;

    requires java.net.http;
    requires jdk.httpserver;   // приймання відповіді Google на 127.0.0.1 (GoogleSignIn)
    requires org.postgresql.jdbc;

    requires java.prefs;
    requires com.zaxxer.hikari;
    requires java.sql;
    requires jbcrypt;
    requires javafx.media;
    requires io.github.cdimascio.dotenv.java;

    requires com.fasterxml.jackson.databind;
    requires com.fasterxml.jackson.core;
    requires com.fasterxml.jackson.annotation;

    requires com.google.zxing;

    // дзвінки (WebRTC)
    requires webrtc.java;

    opens edu.linkup to javafx.fxml;
    exports edu.linkup;

    exports edu.linkup.controller;
    opens edu.linkup.controller to javafx.fxml;

    exports edu.linkup.controller.chat to javafx.fxml;   // ChatInput у main-view.fxml

    exports edu.linkup.model;
    exports edu.linkup.utils;
    exports edu.linkup.call;
    opens edu.linkup.utils to javafx.fxml;
}