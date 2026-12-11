package com.example.individual;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public class individual extends Application {
    private static final int N = 5;     // Количество философов и вилок
    private static final int MEALS = 3; // Сколько раз пообедает каждый философ

    private final Label[] philLabels = new Label[N];
    private final Label[] forkLabels = new Label[N];
    private final TextArea logArea = new TextArea();
    private final Button restartBtn = new Button("Перезапустить");
    private ExecutorService pool;

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        HBox philRow = new HBox(12), forkRow = new HBox(12);
        for (int i = 0; i < N; i++) {
            philLabels[i] = new Label("Ф" + (i + 1) + ": старт");
            forkLabels[i] = new Label("В" + (i + 1) + ": своб.");
            philRow.getChildren().add(philLabels[i]);
            forkRow.getChildren().add(forkLabels[i]);
        }

        logArea.setEditable(false);
        logArea.setStyle("-fx-font-family: 'Consolas', monospace;");
        VBox.setVgrow(logArea, Priority.ALWAYS);
        restartBtn.setOnAction(e -> startSimulation());

        VBox root = new VBox(8, philRow, forkRow, logArea, restartBtn);
        root.setPadding(new Insets(10));

        stage.setTitle("Обедающие философы");
        stage.setScene(new Scene(root, 720, 480));
        stage.setOnCloseRequest(e -> { if (pool != null) pool.shutdownNow(); });
        stage.show();

        startSimulation();
    }

    private void startSimulation() {
        logArea.clear();
        restartBtn.setDisable(true);

        Thread controller = new Thread(() -> {
            ReentrantLock[] forks = new ReentrantLock[N];
            for (int i = 0; i < N; i++) {
                forks[i] = new ReentrantLock(true);
                setFork(i, "своб.");
            }

            log("Рассадка (соседние вилки): Ф1[В1,В2]  Ф2[В2,В3]  Ф3[В3,В4]  Ф4[В4,В5]  Ф5[В5,В1]");

            pool = Executors.newFixedThreadPool(N);
            for (int i = 0; i < N; i++) {
                final int id = i;
                pool.execute(() -> dine(id, forks));
            }

            pool.shutdown();
            while (!pool.isTerminated()) Thread.yield();

            log("Все философы пообедали без взаимной блокировки");
            Platform.runLater(() -> restartBtn.setDisable(false));
        });
        controller.start();
    }

    private void dine(int id, ReentrantLock[] forks) {
        int num = id + 1;
        int left = id, right = (id + 1) % N; // Только две соседние вилки

        int first = Math.min(left, right), second = Math.max(left, right);
        String firstSide = (first == left) ? "левую" : "правую";
        String secondSide = (second == left) ? "левую" : "правую";

        for (int meal = 1; meal <= MEALS; meal++) {
            setPhil(id, "думает");
            log("Философ №" + num + " размышляет...");
            Thread.yield();

            forks[first].lock();
            try {
                setFork(first, "Ф" + num);
                setPhil(id, "держит В" + (first + 1));
                log("Философ №" + num + " взял 1-ю вилку (" + firstSide + " №" + (first + 1)
                        + "), ждет 2-ю (" + secondSide + " №" + (second + 1) + ")");
                Thread.yield();

                forks[second].lock();
                try {
                    setFork(second, "Ф" + num);
                    setPhil(id, "ест (" + meal + "/" + MEALS + ")");
                    log("Философ №" + num + " взял 2-ю вилку (" + secondSide + " №" + (second + 1)
                            + ") и ЕСТ (" + meal + "/" + MEALS + ")");
                    Thread.yield();
                } finally {
                    log("Философ №" + num + " положил " + secondSide + " вилку №" + (second + 1));
                    setFork(second, "своб.");
                    forks[second].unlock();
                }
            } finally {
                log("Философ №" + num + " положил " + firstSide + " вилку №" + (first + 1));
                setFork(first, "своб.");
                forks[first].unlock();
            }
        }
        setPhil(id, "сыт");
        log("Философ №" + num + " завершил трапезу.");
    }

    private void setPhil(int id, String text) {
        Platform.runLater(() -> philLabels[id].setText("Ф" + (id + 1) + ": " + text));
    }

    private void setFork(int id, String text) {
        Platform.runLater(() -> forkLabels[id].setText("В" + (id + 1) + ": " + text));
    }

    private void log(String msg) {
        System.out.println(msg);
        Platform.runLater(() -> logArea.appendText(msg + "\n"));
    }
}