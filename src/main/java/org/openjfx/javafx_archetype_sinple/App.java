package org.openjfx.javafx_archetype_sinple;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.awt.Desktop;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class App extends Application {

    private TextArea logArea;

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("PDF Text Fixer & Dictionary");

        VBox root = new VBox(10);
        root.setPadding(new Insets(15));

        // PDF Processing UI
        Label pdfLabel = new Label("1. Обработка на PDF файл:");
        Button selectPdfButton = new Button("Избери PDF и обработи");

        // Dictionary UI
        Label dictLabel = new Label("2. Проверка на съмнителна дума в Slovored:");
        TextField wordInput = new TextField();
        wordInput.setPromptText("Въведи дума тук...");
        Button checkWordButton = new Button("Провери в Slovored");

        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.setPrefHeight(300);

        selectPdfButton.setOnAction(e -> {
            FileChooser fileChooser = new FileChooser();
            fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Files", "*.pdf"));
            File selectedFile = fileChooser.showOpenDialog(primaryStage);
            if (selectedFile != null) {
                processPdfFile(selectedFile);
            }
        });

        checkWordButton.setOnAction(e -> {
            String word = wordInput.getText().trim();
            if (!word.isEmpty()) {
                checkWordInSlovored(word);
            } else {
                logArea.appendText("Моля, въведете дума за проверка.\n");
            }
        });

        root.getChildren().addAll(pdfLabel, selectPdfButton, new Separator(), dictLabel, wordInput, checkWordButton, new Separator(), logArea);

        Scene scene = new Scene(root, 600, 550);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private void processPdfFile(File pdfFile) {
        logArea.appendText("Четене на файл: " + pdfFile.getName() + "...\n");
        new Thread(() -> {
            try (PDDocument document = PDDocument.load(pdfFile)) {
                PDFTextStripper pdfStripper = new PDFTextStripper();
                String text = pdfStripper.getText(document);

                List<String> correctedWordsLog = new ArrayList<>();
                String correctedText = fixBrokenWords(text, correctedWordsLog);

                // Запазване на коригирания текст
                String outputFilePath = pdfFile.getAbsolutePath().replace(".pdf", "_fixed.txt");
                saveTextToFile(correctedText, outputFilePath);

                // Запазване на лога
                String logFilePath = pdfFile.getAbsolutePath().replace(".pdf", "_log.txt");
                saveLogToFile(correctedWordsLog, logFilePath);

                Platform.runLater(() -> {
                    logArea.appendText("Готово! Файлът е запазен като: " + outputFilePath + "\n");
                    logArea.appendText("Лог с поправените думи е запазен в: " + logFilePath + "\n");
                    logArea.appendText("Поправени са общо " + correctedWordsLog.size() + " случая.\n\n");
                });

            } catch (Exception ex) {
                Platform.runLater(() -> logArea.appendText("Грешка при обработка: " + ex.getMessage() + "\n"));
                ex.printStackTrace();
            }
        }).start();
    }

    private String fixBrokenWords(String text, List<String> logList) {
        String result = text;

        // 1. ПРАВИЛО Б: "по-" и "най-", разделени на нов ред (запазваме тирето)
        Pattern patternPoNai = Pattern.compile("(?i)\\b(по|най)\\s*-\\s*\\r?\\n\\s*([а-яА-Я]+)");
        Matcher matcherPoNai = patternPoNai.matcher(result);
        StringBuffer sb1 = new StringBuffer();
        while (matcherPoNai.find()) {
            String original = matcherPoNai.group(0);
            String fixed = matcherPoNai.group(1).toLowerCase() + "-" + matcherPoNai.group(2);
            logList.add("Поправено (степен): [ " + original.replace("\n", "\\n").replace("\r", "") + " ] -> " + fixed);
            matcherPoNai.appendReplacement(sb1, fixed);
        }
        matcherPoNai.appendTail(sb1);
        result = sb1.toString();

        // 2. ПРАВИЛО А: Разделени думи с тире на нов ред (напр. регу- \n лиране -> слива се напълно)
        Pattern patternHyphen = Pattern.compile("([а-яА-Я]+)\\s*-\\s*\\r?\\n\\s*([а-яА-Я]+)");
        Matcher matcherHyphen = patternHyphen.matcher(result);
        StringBuffer sb2 = new StringBuffer();
        while (matcherHyphen.find()) {
            String original = matcherHyphen.group(0);
            String fixed = matcherHyphen.group(1) + matcherHyphen.group(2);
            logList.add("Поправено (слято): [ " + original.replace("\n", "\\n").replace("\r", "") + " ] -> " + fixed);
            matcherHyphen.appendReplacement(sb2, fixed);
        }
        matcherHyphen.appendTail(sb2);
        result = sb2.toString();

        // 3. ПРАВИЛО В: Думи, разделени само от нов ред без тире (напр. земя \n въздух -> заменя се с интервал)
        Pattern patternNewline = Pattern.compile("([а-яА-Яa-zA-Z]+)\\s*\\r?\\n\\s*([а-яА-Яa-zA-Z]+)");
        Matcher matcherNewline = patternNewline.matcher(result);
        StringBuffer sb3 = new StringBuffer();
        while (matcherNewline.find()) {
            String original = matcherNewline.group(0);
            String fixed = matcherNewline.group(1) + " " + matcherNewline.group(2);
            logList.add("Поправено (нов ред към интервал): [ " + original.replace("\n", "\\n").replace("\r", "") + " ] -> " + fixed);
            matcherNewline.appendReplacement(sb3, fixed);
        }
        matcherNewline.appendTail(sb3);
        result = sb3.toString();

        return result;
    }

    private void saveTextToFile(String text, String filePath) throws IOException {
        try (FileWriter writer = new FileWriter(filePath, StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }

    private void saveLogToFile(List<String> logList, String filePath) throws IOException {
        try (FileWriter writer = new FileWriter(filePath, StandardCharsets.UTF_8)) {
            writer.write("Лог на коригираните думи:\n");
            writer.write("========================\n");
            for (String entry : logList) {
                writer.write(entry + "\n");
            }
        }
    }

    private void checkWordInSlovored(String word) {
        if (word == null || word.trim().isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Внимание", "Моля, въведете дума за проверка.");
            return;
        }

        try {
            // Encode the word properly for Cyrillic characters
            String encodedWord = URLEncoder.encode(word.trim(), "UTF-8");

            // Use the correct endpoint for all dictionaries
            String urlString = "https://slovored.com/search/all/" + encodedWord;
            URI uri = new URI(urlString);

            // Open the default system browser
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
            } else {
                showAlert(Alert.AlertType.ERROR, "Грешка", "Вашата операционна система не поддържа автоматично отваряне на браузър. Моля, посетете: " + urlString);
            }
        } catch (Exception e) {
            e.printStackTrace();
            showAlert(Alert.AlertType.ERROR, "Грешка", "Възникна проблем при отварянето на сайта: " + e.getMessage());
        }
    }

    private void showAlert(AlertType type, String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(type);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }

    public static void main(String[] args) {
        launch(args);
    }
}