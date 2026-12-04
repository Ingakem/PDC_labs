package com.example.lab1;

import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class Main extends Application {

    int X = 4;
    int Y = 3;
    int Z = 50;
    int D = 10;

    char[] VOWELS = {'а', 'е', 'ё', 'и', 'о', 'у', 'ы', 'э', 'ю', 'я'};

    TextArea resultArea;
    Button startButton;
    ExecutorService executor;

    private enum StoreResult {
        SUCCESS, STOP
    }

    @Override
    public void start(Stage stage) {
        Label label = new Label(X + " производителя, " + Y
                + " потребителя, склад на " + D + " букв.\n"
                + "Общая цель - произвести и потребить " + Z + " букв.");

        startButton = new Button("Запустить");
        startButton.setOnAction(event -> startWork());

        resultArea = new TextArea();
        resultArea.setEditable(false);
        resultArea.setWrapText(true);

        VBox root = new VBox(10, label, startButton, resultArea);
        root.setPadding(new Insets(12));
        VBox.setVgrow(resultArea, Priority.ALWAYS);

        stage.setTitle("Лабораторная работа №6. Вариант 3");
        stage.setScene(new Scene(root, 850, 600));
        stage.show();
    }

    void startWork() {
        startButton.setDisable(true);
        resultArea.setText("Склад пуст (0/" + D + "). Начало работы.\n\n");

        Store store = new Store();
        ExecutorService pool = Executors.newFixedThreadPool(X + Y);
        executor = pool;

        for (int i = 1; i <= X; i++) {
            Runnable task = new Producer("Производитель №" + i, store);
            pool.execute(task);
        }

        for (int i = 1; i <= Y; i++) {
            Runnable task = new Consumer("Потребитель №" + i, store);
            pool.execute(task);
        }

        pool.shutdown();

        Thread coordinator = new Thread(() -> awaitFinish(pool, store), "Координатор");
        coordinator.start();
    }

    void awaitFinish(ExecutorService pool, Store store) {
        while (!pool.isTerminated()) {
            try {
                pool.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                pool.shutdownNow();
            }
        }

        String summary = store.summary();
        Platform.runLater(() -> {
            resultArea.appendText(summary);
            startButton.setDisable(false);
        });
    }

    void printText(String text) {
        Platform.runLater(() -> resultArea.appendText(text));
    }

    class Store {
        ArrayList<Character> stock = new ArrayList<>(D);

        Semaphore canProduce = new Semaphore(D, true);
        Semaphore canConsume = new Semaphore(0, true);
        Semaphore mutex = new Semaphore(1, true);

        int producedCount;
        int consumedCount;
        boolean stopped;

        StoreResult put(String name, Random random) {
            try {
                canProduce.acquire();
                mutex.acquire();
                try {
                    if (stopped) {
                        return StoreResult.STOP;
                    }
                    char letter = VOWELS[random.nextInt(VOWELS.length)];
                    stock.add(letter);
                    producedCount++;

                    printText(name + " добавил: " + letter + " | произведено " + producedCount + "/" + Z + "\n" + stockText());

                    if (stock.size() == D) {
                        printText("Склад полон. Начинается потребление.\n\n");
                        canConsume.release(D);
                    }

                    return StoreResult.SUCCESS;
                } finally {
                    mutex.release();
                }
            } catch (InterruptedException e) {
                return stopAfterInterrupt();
            }
        }

        StoreResult get(String name) {
            try {
                canConsume.acquire();
                mutex.acquire();
                try {
                    if (stopped) {
                        return StoreResult.STOP;
                    }

                    char letter = stock.remove(0);
                    consumedCount++;

                    printText(name + " взял: " + letter + " | потреблено " + consumedCount + "/" + Z + "\n" + stockText());

                    if (stock.isEmpty()) {
                        printText("Склад пуст.\n\n");

                        if (consumedCount == Z) {
                            stopTasks();
                        } else {
                            int nextBatch = Math.min(D, Z - producedCount);
                            canProduce.release(nextBatch);
                        }
                    }

                    return StoreResult.SUCCESS;
                } finally {
                    mutex.release();
                }
            } catch (InterruptedException e) {
                return stopAfterInterrupt();
            }
        }

        void stopTasks() {
            if (!stopped) {
                stopped = true;

                canProduce.release(X);
                canConsume.release(Y);
            }
        }

        StoreResult stopAfterInterrupt() {
            mutex.acquireUninterruptibly();
            try {
                stopTasks();
            } finally {
                mutex.release();
            }

            return StoreResult.STOP;
        }

        String stockText() {
            return "Склад (" + stock.size() + "/" + D + "): " + stock + "\n";
        }

        String summary() {
            String heading;

            if (consumedCount == Z) {
                heading = "Работа завершена.";
            } else {
                heading = "Работа прервана.";
            }

            return "\n" + heading + "\n"
                    + "Всего произведено: " + producedCount + " букв.\n"
                    + "Всего потреблено: " + consumedCount + " букв.\n"
                    + "Осталось на складе: " + stock.size() + " букв.\n";
        }
    }

    class Producer implements Runnable {
        String name;
        Store store;
        Random random = new Random();

        Producer(String name, Store store) {
            this.name = name;
            this.store = store;
        }

        @Override
        public void run() {
            while (true) {
                StoreResult result = store.put(name, random);
                if (result == StoreResult.STOP) {
                    break;
                }
            }
            printText(name + " завершил работу.\n");
        }
    }

    class Consumer implements Runnable {
        final String name;
        final Store store;

        Consumer(String name, Store store) {
            this.name = name;
            this.store = store;
        }

        @Override
        public void run() {
            while (true) {
                StoreResult result = store.get(name);
                if (result == StoreResult.STOP) {
                    break;
                }
            }
            printText(name + " завершил работу.\n");
        }
    }

    @Override
    public void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}