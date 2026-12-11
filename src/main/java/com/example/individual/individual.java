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

    private final Label[] states = new Label[N];
    private final TextArea logArea = new TextArea();
    private final Button restartBtn = new Button("Перезапустить");
    private ExecutorService pool;

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        HBox statusRow = new HBox(10);
        for (int i = 0; i < N; i++) {
            states[i] = new Label("Ф" + (i + 1) + ": старт");
            statusRow.getChildren().add(states[i]);
        }

        logArea.setEditable(false);
        logArea.setStyle("-fx-font-family: 'Consolas', monospace;");
        VBox.setVgrow(logArea, Priority.ALWAYS);
        restartBtn.setOnAction(e -> startSimulation());

        VBox root = new VBox(8, statusRow, logArea, restartBtn);
        root.setPadding(new Insets(10));

        stage.setTitle("Обедающие философы (ReentrantLock + иерархия ресурсов)");
        stage.setScene(new Scene(root, 640, 440));
        stage.setOnCloseRequest(e -> { if (pool != null) pool.shutdownNow(); });
        stage.show();

        startSimulation();
    }

    private void startSimulation() {
        logArea.clear();
        restartBtn.setDisable(true);

        Thread controller = new Thread(() -> {
            ReentrantLock[] forks = new ReentrantLock[N];
            for (int i = 0; i < N; i++) forks[i] = new ReentrantLock(true);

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
        int left = id, right = (id + 1) % N;
        int first = Math.min(left, right), second = Math.max(left, right);

        for (int meal = 1; meal <= MEALS; meal++) {
            setState(id, "думает");
            log("Философ №" + (id + 1) + " размышляет...");
            Thread.yield();

            forks[first].lock();
            try {
                forks[second].lock();
                try {
                    setState(id, "ест (" + meal + "/" + MEALS + ")");
                    log("Философ №" + (id + 1) + " ест (" + meal + "/" + MEALS
                            + ") вилками [" + (first + 1) + ", " + (second + 1) + "]");
                    Thread.yield();
                } finally {
                    forks[second].unlock();
                }
            } finally {
                forks[first].unlock();
            }
        }
        setState(id, "сыт");
        log("Философ №" + (id + 1) + " завершил трапезу.");
    }

    private void setState(int id, String text) {
        Platform.runLater(() -> states[id].setText("Ф" + (id + 1) + ": " + text));
    }

    private void log(String msg) {
        System.out.println(msg);
        Platform.runLater(() -> logArea.appendText(msg + "\n"));
    }
}