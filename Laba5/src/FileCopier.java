import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.time.*;

public class FileCopier {

    // Функция копирования одного файла
    public void copyFile(String sourcePath, String destPath) throws IOException {
        File sourceFile = new File(sourcePath);
        File destFile = new File(destPath);

        // Создаем директорию назначения, если она не существует
        Path destParent = destFile.toPath().getParent();
        if (destParent != null) {
            Files.createDirectories(destParent);
        }

        try (InputStream input = new FileInputStream(sourceFile);
             OutputStream output = new FileOutputStream(destFile)) {

            byte[] buffer = new byte[8192]; // Буфер 8 КБ для лучшей производительности
            int bytesRead;
            while ((bytesRead = input.read(buffer)) != -1) {
                output.write(buffer, 0, bytesRead);
            }
        }
        System.out.println("Скопирован: " + sourcePath + " -> " + destPath);
    }

    // Последовательное копирование
    public Duration sequentialCopy(List<Pair<String, String>> filePairs) {
        System.out.println("\n=== ПОСЛЕДОВАТЕЛЬНОЕ КОПИРОВАНИЕ ===");
        long startTime = System.nanoTime();

        for (int i = 0; i < filePairs.size(); i++) {
            Pair<String, String> pair = filePairs.get(i);
            System.out.println("Начато копирование " + (i + 1) + "/" + filePairs.size());
            try {
                copyFile(pair.first, pair.second);
            } catch (IOException e) {
                System.err.println("Ошибка при копировании " + pair.first + ": " + e.getMessage());
            }
        }

        long endTime = System.nanoTime();
        return Duration.ofNanos(endTime - startTime);
    }

    // Параллельное копирование с использованием ExecutorService
    public Duration parallelCopy(List<Pair<String, String>> filePairs) throws InterruptedException {
        System.out.println("\n=== ПАРАЛЛЕЛЬНОЕ КОПИРОВАНИЕ ===");
        long startTime = System.nanoTime();

        ExecutorService executor = Executors.newFixedThreadPool(Math.min(filePairs.size(), Runtime.getRuntime().availableProcessors()));
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < filePairs.size(); i++) {
            final int index = i;
            final Pair<String, String> pair = filePairs.get(i);

            Future<?> future = executor.submit(() -> {
                System.out.println("Начато параллельное копирование " + (index + 1) + "/" + filePairs.size());
                try {
                    copyFile(pair.first, pair.second);
                } catch (IOException e) {
                    System.err.println("Ошибка при параллельном копировании " + pair.first + ": " + e.getMessage());
                }
            });
            futures.add(future);
        }

        // Ожидаем завершения всех задач
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (ExecutionException e) {
                System.err.println("Ошибка выполнения: " + e.getCause().getMessage());
            }
        }

        executor.shutdown();
        executor.awaitTermination(1, TimeUnit.MINUTES);

        long endTime = System.nanoTime();
        return Duration.ofNanos(endTime - startTime);
    }

    public static void main(String[] args) {
        FileCopier fileCopier = new FileCopier();

        // Список файлов для копирования (замените на реальные пути)
        List<Pair<String, String>> filePairs = Arrays.asList(
                new Pair<>("file1.txt", "output/copy1.txt"),
                new Pair<>("file2.txt", "output/copy2.txt")
        );

        // Проверяем существование исходных файлов
        for (Pair<String, String> pair : filePairs) {
            File sourceFile = new File(pair.first);
            if (!sourceFile.exists()) {
                // Создаем тестовые файлы, если они не существуют
                try {
                    String content = "Это тестовое содержимое файла " + pair.first + "\n" +
                            "Строка 2\nСтрока 3\n" +
                            "x".repeat(1000); // Добавляем немного данных
                    Files.writeString(sourceFile.toPath(), content);
                    System.out.println("Создан тестовый файл: " + pair.first);
                } catch (IOException e) {
                    System.err.println("Ошибка при создании тестового файла: " + e.getMessage());
                }
            }
        }

        try {
            // Последовательное копирование
            Duration sequentialTime = fileCopier.sequentialCopy(filePairs);
            System.out.println("Время последовательного копирования: " + formatDuration(sequentialTime));

            // Небольшая пауза между тестами
            Thread.sleep(1000);

            // Параллельное копирование (копируем в другие файлы)
            List<Pair<String, String>> parallelFilePairs = Arrays.asList(
                    new Pair<>("file1.txt", "output/parallel_copy1.txt"),
                    new Pair<>("file2.txt", "output/parallel_copy2.txt")
            );

            Duration parallelTime = fileCopier.parallelCopy(parallelFilePairs);
            System.out.println("Время параллельного копирования: " + formatDuration(parallelTime));

            // Сравнение результатов
            System.out.println("\n=== РЕЗУЛЬТАТЫ СРАВНЕНИЯ ===");
            System.out.println("Последовательное копирование: " + formatDuration(sequentialTime));
            System.out.println("Параллельное копирование: " + formatDuration(parallelTime));

            long difference = sequentialTime.toNanos() - parallelTime.toNanos();
            double speedup = parallelTime.toNanos() > 0 ?
                    (double) sequentialTime.toNanos() / parallelTime.toNanos() : 0.0;

            if (parallelTime.toNanos() < sequentialTime.toNanos()) {
                System.out.println("Параллельное копирование быстрее на: " + formatDuration(Duration.ofNanos(difference)));
                System.out.println("Ускорение: " + String.format("%.2f", speedup) + "x");
            } else if (parallelTime.toNanos() > sequentialTime.toNanos()) {
                System.out.println("Последовательное копирование быстрее на: " + formatDuration(Duration.ofNanos(-difference)));
                System.out.println("Замедление: " + String.format("%.2f", 1.0 / speedup) + "x");
            } else {
                System.out.println("Время выполнения одинаковое");
            }

            // Проверяем целостность копий
            System.out.println("\n=== ПРОВЕРКА ЦЕЛОСТНОСТИ ===");
            checkFileIntegrity(filePairs);
            checkFileIntegrity(parallelFilePairs);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Программа прервана: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
        }

        // Запускаем простой пример
        simpleExample();
    }

    // Вспомогательный метод для проверки целостности файлов
    private static void checkFileIntegrity(List<Pair<String, String>> filePairs) {
        for (Pair<String, String> pair : filePairs) {
            try {
                String sourceContent = Files.readString(Path.of(pair.first));
                String destContent = Files.readString(Path.of(pair.second));
                String sourceFileName = new File(pair.first).getName();
                String destFileName = new File(pair.second).getName();
                boolean success = sourceContent.equals(destContent);
                System.out.println(sourceFileName + " -> " + destFileName + ": " +
                        (success ? "✓ Успех" : "✗ Ошибка"));
            } catch (IOException e) {
                System.err.println("Ошибка при проверке целостности: " + e.getMessage());
            }
        }
    }

    // Вспомогательный метод для форматирования Duration
    private static String formatDuration(Duration duration) {
        long minutes = duration.toMinutes();
        long seconds = duration.toSecondsPart();
        long millis = duration.toMillisPart();
        long nanos = duration.toNanosPart() % 1_000_000;

        if (minutes > 0) {
            return String.format("%d мин %d сек %d мс", minutes, seconds, millis);
        } else if (seconds > 0) {
            return String.format("%d сек %d мс", seconds, millis);
        } else {
            return String.format("%d мс %d нс", millis, nanos);
        }
    }

    // Альтернативная версия с более простым использованием
    public static void simpleExample() {
        FileCopier copier = new FileCopier();

        List<Pair<String, String>> files = Arrays.asList(
                new Pair<>("document1.txt", "backup/doc1_backup.txt"),
                new Pair<>("document2.txt", "backup/doc2_backup.txt")
        );

        // Создаем тестовые файлы
        for (Pair<String, String> file : files) {
            try {
                String content = "Тестовые данные для " + file.first + "\n" +
                        "Линия ".repeat(100);
                Files.writeString(Path.of(file.first), content);
            } catch (IOException e) {
                System.err.println("Ошибка при создании тестового файла: " + e.getMessage());
            }
        }

        System.out.println("\n=== ПРОСТОЙ ПРИМЕР ===");

        try {
            // Последовательное копирование
            Duration seqTime = copier.sequentialCopy(files);
            System.out.println("Последовательное: " + formatDuration(seqTime));

            Thread.sleep(500);

            // Параллельное копирование
            List<Pair<String, String>> parallelFiles = new ArrayList<>();
            for (Pair<String, String> file : files) {
                parallelFiles.add(new Pair<>(
                        file.first,
                        file.second.replace("backup/", "backup/parallel_")
                ));
            }

            Duration parTime = copier.parallelCopy(parallelFiles);
            System.out.println("Параллельное: " + formatDuration(parTime));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Простой пример прерван: " + e.getMessage());
        } catch (Exception e) {
            System.err.println("Ошибка в простом примере: " + e.getMessage());
        }
    }

    // Простой класс Pair для замены Kotlin Pair
    public static class Pair<A, B> {
        public final A first;
        public final B second;

        public Pair(A first, B second) {
            this.first = first;
            this.second = second;
        }

        @Override
        public String toString() {
            return "(" + first + ", " + second + ")";
        }
    }
}