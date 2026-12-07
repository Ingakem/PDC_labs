package com.example.lab1;

import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class lab5 extends Application {
    public static final int X = 2, Y = 5, Z = 3, D = 12, F = 2;
    public static final int TOTAL_OBJECTS = Y * Z;

    private TextArea logArea;
    private ProgressBar capacityBar;
    private Label statusLabel;
    private Button restartBtn;
    private ExecutorService executor;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        statusLabel = new Label("Склад: 0 / " + D);
        capacityBar = new ProgressBar(0);
        capacityBar.setMaxWidth(Double.MAX_VALUE);

        logArea = new TextArea();
        logArea.setEditable(false);
        logArea.setStyle("-fx-font-family: 'Consolas', monospace;");
        VBox.setVgrow(logArea, Priority.ALWAYS);

        restartBtn = new Button("Перезапустить");
        restartBtn.setOnAction(e -> startSimulation());

        VBox root = new VBox(8, statusLabel, capacityBar, logArea, restartBtn);
        root.setPadding(new Insets(10));

        stage.setTitle("ЛР №5 — Вариант 5 (Пул потоков, Производитель-Потребитель)");
        stage.setScene(new Scene(root, 680, 480));
        stage.setOnCloseRequest(e -> {
            if (executor != null) executor.shutdownNow();
        });
        stage.show();

        startSimulation();
    }

    private void startSimulation() {
        logArea.clear();
        restartBtn.setDisable(true);

        Thread controller = new Thread(() -> {
            Store store = new Store(this);
            executor = Executors.newFixedThreadPool(X + Y);

            // Чередующийся запуск задач в пуле для одновременного входа в конкуренцию
            int max = Math.max(X, Y);
            for (int i = 1; i <= max; i++) {
                if (i <= Y) executor.execute(new Consumer(store, i));
                if (i <= X) executor.execute(new Producer(store, i));
            }

            executor.shutdown();
            while (store.getFinishedConsumers() < Y) {
                Thread.yield();
            }
            executor.shutdownNow();
            while (!executor.isTerminated()) {
                Thread.yield();
            }

            store.printReport();
            Platform.runLater(() -> restartBtn.setDisable(false));
        });
        controller.start();
    }

    public void updateUI(String message, int currentSize) {
        System.out.println(message);
        Platform.runLater(() -> {
            logArea.appendText(message + "\n");
            capacityBar.setProgress((double) currentSize / D);
            statusLabel.setText("Склад: " + currentSize + " / " + D
                    + (currentSize == 0 ? " (Склад пуст)" : currentSize >= D ? " (Склад полон)" : ""));
        });
    }
}

class Store {
    // Честная блокирующая очередь (fair = true) обеспечивает потокобезопасность и конкуренцию без synchronized
    private final BlockingQueue<Integer> buffer = new ArrayBlockingQueue<>(lab5.D, true);
    private final AtomicInteger totalProduced = new AtomicInteger(0);
    private final AtomicInteger totalConsumed = new AtomicInteger(0);
    private final AtomicInteger finishedConsumers = new AtomicInteger(0);
    private final Map<Integer, AtomicInteger> consumerCounters = new ConcurrentHashMap<>();
    private final lab5 app;

    public Store(lab5 app) {
        this.app = app;
        for (int i = 1; i <= lab5.Y; i++) {
            consumerCounters.put(i, new AtomicInteger(0));
        }
    }

    public boolean canProduce() {
        return totalProduced.get() < lab5.TOTAL_OBJECTS && finishedConsumers.get() < lab5.Y;
    }

    public int getFinishedConsumers() {
        return finishedConsumers.get();
    }

    public void markConsumerFinished(int id) {
        finishedConsumers.incrementAndGet();
        log("[Потребитель №" + id + "] удовлетворен (" + lab5.Z + " объекта). Задача завершена.");
    }

    public void log(String msg) {
        app.updateUI(msg, buffer.size());
    }

    public boolean put(int producerId, int a, int b) {
        if (buffer.remainingCapacity() < lab5.F) {
            log("[Производитель №" + producerId + "] Склад полон (" + buffer.size() + "/" + lab5.D + "), ожидание...");
        }
        try {
            buffer.put(a);
            buffer.put(b);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        int produced = totalProduced.addAndGet(lab5.F);
        int size = buffer.size();
        log("[Производитель №" + producerId + "] произвел: " + a + ", " + b
                + " | Всего произведено: " + produced
                + " | На складе: " + size + "/" + lab5.D + " -> " + buffer
                + (size >= lab5.D ? " (Склад полон)" : ""));
        return true;
    }

    public boolean get(int consumerId) {
        if (buffer.isEmpty()) {
            log("[Потребитель №" + consumerId + "] Склад пуст, ожидание...");
        }
        int item;
        try {
            item = buffer.take();
        } catch (InterruptedException e) {
            e.printStackTrace();
            return false;
        }
        int personal = consumerCounters.get(consumerId).incrementAndGet();
        int consumed = totalConsumed.incrementAndGet();
        int size = buffer.size();
        log("[Потребитель №" + consumerId + "] взял: " + item
                + " | Потреблено: " + personal + "/" + lab5.Z
                + " | Всего: " + consumed
                + " | На складе: " + size + "/" + lab5.D
                + (size == 0 ? " (Склад пуст)" : " -> " + buffer));
        return true;
    }

    public void printReport() {
        StringBuilder sb = new StringBuilder("\nИТОГОВЫЙ ОТЧЕТ\n");
        sb.append("Общее количество произведенных объектов: ").append(totalProduced.get()).append("\n");
        sb.append("Всего потреблено: ").append(totalConsumed.get()).append("\n");
        consumerCounters.forEach((id, count) ->
                sb.append("Потребитель №").append(id).append(": ").append(count.get()).append(" объекта(ов)\n"));
        sb.append("Все потоки завершены");
        log(sb.toString());
    }
}

class Producer implements Runnable {
    private final Store store;
    private final int id;
    private final int[] evenNumbers = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20};

    public Producer(Store store, int id) {
        this.store = store;
        this.id = id;
    }

    @Override
    public void run() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        while (store.canProduce() && !Thread.currentThread().isInterrupted()) {
            int a = evenNumbers[rnd.nextInt(evenNumbers.length)];
            int b = evenNumbers[rnd.nextInt(evenNumbers.length)];
            if (!store.put(id, a, b)) break;
            Thread.yield();
        }
        store.log("[Производитель №" + id + "] завершил работу.");
    }
}

class Consumer implements Runnable {
    private final Store store;
    private final int id;

    public Consumer(Store store, int id) {
        this.store = store;
        this.id = id;
    }

    @Override
    public void run() {
        for (int i = 0; i < lab5.Z; i++) {
            if (!store.get(id)) return;
            Thread.yield();
        }
        store.markConsumerFinished(id);
    }
}