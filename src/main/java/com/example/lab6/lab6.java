package com.example.lab6;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public class lab6 extends Application {
    // Вариант №5: X=2 производителя, Y=5 потребителей, Z=60 объектов, D=12 склад, F=1 четное число
    private static final int X = 2, Y = 5, Z = 60, D = 12;
    private static final int[] EVENS = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20};

    private final TextArea logArea = new TextArea();
    private final ProgressBar bar = new ProgressBar(0);
    private final Label status = new Label("Склад: 0 / " + D + " | Фаза: FILL");
    private final Button restartBtn = new Button("Перезапустить");
    private ExecutorService executor;
    private Phaser activePhaser;

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        bar.setMaxWidth(Double.MAX_VALUE);
        logArea.setEditable(false);
        logArea.setStyle("-fx-font-family: 'Consolas', monospace;");
        VBox.setVgrow(logArea, Priority.ALWAYS);
        restartBtn.setOnAction(e -> startSimulation());

        VBox root = new VBox(8, status, bar, logArea, restartBtn);
        root.setPadding(new Insets(10));
        stage.setTitle("ЛР №6 — Вариант 5 (Phaser + ReentrantLock, FILL → DRAIN)");
        stage.setScene(new Scene(root, 700, 500));
        stage.setOnCloseRequest(e -> {
            if (activePhaser != null) activePhaser.forceTermination();
            if (executor != null) executor.shutdownNow();
        });
        stage.show();
        startSimulation();
    }

    private void startSimulation() {
        logArea.clear();
        restartBtn.setDisable(true);

        Thread controller = new Thread(() -> {
            Depot depot = new Depot();
            Phaser phaser = new Phaser(X + Y);
            activePhaser = phaser;
            executor = Executors.newFixedThreadPool(X + Y);

            for (int i = 1; i <= Math.max(X, Y); i++) {
                final int id = i;
                if (id <= X) executor.execute(() -> runProducer("Производитель №" + id, depot, phaser));
                if (id <= Y) executor.execute(() -> runConsumer("Потребитель №" + id, depot, phaser));
            }

            executor.shutdown();
            while (!executor.isTerminated()) Thread.yield();

            log("Готово: произведено " + depot.producedTotal + " и потреблено "
                    + depot.consumedTotal + " четных чисел в циклах FILL → DRAIN", 0, "ЗАВЕРШЕНО");
            Platform.runLater(() -> restartBtn.setDisable(false));
        });
        controller.start();
    }

    private void runProducer(String name, Depot depot, Phaser phaser) {
        while (!depot.done && !phaser.isTerminated()) {
            if (phaser.getPhase() % 2 == 0) {
                while (!depot.done && depot.tryProduce(name)) {
                    Thread.yield();
                }
            }
            phaser.arriveAndAwaitAdvance();
        }
        phaser.arriveAndDeregister();
    }

    private void runConsumer(String name, Depot depot, Phaser phaser) {
        while (!depot.done && !phaser.isTerminated()) {
            if (phaser.getPhase() % 2 == 1) {
                while (!depot.done && depot.tryConsume(name)) {
                    Thread.yield();
                }
            }
            phaser.arriveAndAwaitAdvance();
        }
        phaser.arriveAndDeregister();
    }

    private void log(String msg, int size, String phaseText) {
        System.out.println(msg);
        Platform.runLater(() -> {
            logArea.appendText(msg + "\n");
            bar.setProgress((double) size / D);
            status.setText("Склад: " + size + " / " + D + " | Фаза: " + phaseText);
        });
    }

    private class Depot {
        final Deque<Integer> buffer = new ArrayDeque<>(D);
        final ReentrantLock lock = new ReentrantLock(true);
        int producedTotal = 0;
        int consumedTotal = 0;
        volatile boolean done = false;

        boolean tryProduce(String name) {
            lock.lock();
            try {
                if (producedTotal >= Z || buffer.size() == D) return false;
                int value = EVENS[ThreadLocalRandom.current().nextInt(EVENS.length)];
                buffer.addLast(value);
                producedTotal++;
                int size = buffer.size();
                log(name + " произвел: " + value + " | Склад: " + size + "/" + D
                        + " | Всего произведено: " + producedTotal + "/" + Z, size, "FILL");
                if (size == D) {
                    log(">>> Склад полон (" + size + "/" + D + ") — переход к фазе DRAIN", size, "Склад полон");
                }
                return true;
            } finally {
                lock.unlock();
            }
        }

        boolean tryConsume(String name) {
            lock.lock();
            try {
                if (buffer.isEmpty()) return false;
                int value = buffer.removeFirst();
                consumedTotal++;
                int size = buffer.size();
                log(name + " потребил: " + value + " | Склад: " + size + "/" + D
                        + " | Всего потреблено: " + consumedTotal + "/" + Z, size, "DRAIN");
                if (buffer.isEmpty()) {
                    log("<<< Склад пуст (0/" + D + ") — переход к фазе FILL", 0, "Склад пуст");
                    if (consumedTotal >= Z) done = true;
                }
                return true;
            } finally {
                lock.unlock();
            }
        }
    }
}