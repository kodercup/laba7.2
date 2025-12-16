import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Imagedownload {

    public static boolean downloadFile(String fileUrl, String savePath) throws IOException {
        URL url = new URL(fileUrl);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);


        String contentType = connection.getContentType();
        if (contentType != null && !contentType.startsWith("image/")) {
            System.out.println("Это может быть не изображение: " + contentType);
        }

        int responseCode = connection.getResponseCode();
        if (responseCode != 200) {
            throw new IOException("HTTP ошибка: " + responseCode);
        }

        File outputFile = new File(savePath);
        outputFile.getParentFile().mkdirs();

        try (InputStream input = connection.getInputStream();
             FileOutputStream output = new FileOutputStream(outputFile)) {

            byte[] buffer = new byte[8192];
            int bytesRead;
            long total = 0;
            long size = connection.getContentLengthLong();

            while ((bytesRead = input.read(buffer)) != -1) {
                output.write(buffer, 0, bytesRead);
                total += bytesRead;

                if (size > 0) {
                    int progress = (int) ((total * 100) / size);
                    if (progress % 20 == 0) {
                        System.out.print("\r" + getProgressBar(progress) + " " + progress + "%");
                    }
                }
            }

            System.out.println("\nСохранено: " + savePath);
            return true;
        }
    }


    public static CompletableFuture<Boolean> downloadAsync(String url, String path) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return downloadFile(url, path);
            } catch (IOException e) {
                System.err.println("Ошибка: " + e.getMessage());
                return false;
            }
        });
    }




    interface LinkSource {
        List<String> getImageLinks() throws IOException;
    }


    static class KeyboardSource implements LinkSource {
        @Override
        public List<String> getImageLinks() throws IOException {
            List<String> links = new ArrayList<>();
            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

            System.out.println("\n=== ВВОД С КЛАВИАТУРЫ ===");
            System.out.println("Введите ссылки на изображения (пустая строка для завершения):");

            String line;
            int count = 1;

            while (true) {
                System.out.print("Ссылка " + count + ": ");
                line = reader.readLine();

                if (line == null || line.trim().isEmpty()) {
                    break;
                }

                if (isImageLink(line.trim())) {
                    links.add(line.trim());
                    count++;
                } else {
                    System.out.println("Не похоже на ссылку на изображение: " + line);
                }
            }

            return links;
        }
    }


    static class FileSource implements LinkSource {
        private final String filePath;

        public FileSource(String filePath) {
            this.filePath = filePath;
        }

        @Override
        public List<String> getImageLinks() throws IOException {
            List<String> links = new ArrayList<>();

            try (BufferedReader reader = new BufferedReader(new FileReader(filePath))) {
                String line;
                int lineNum = 1;

                while ((line = reader.readLine()) != null) {
                    line = line.trim();


                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }

                    if (isImageLink(line)) {
                        links.add(line);
                    } else {
                        System.out.println("Строка " + lineNum + ": не похоже на изображение");
                    }
                    lineNum++;
                }
            }

            return links;
        }
    }


    static class ImageDownloadManager {
        private final String downloadFolder;

        public ImageDownloadManager(String folder) {
            this.downloadFolder = folder;
            new File(folder).mkdirs();
        }


        public void downloadFromSource(LinkSource source) {
            try {
                System.out.println("\nПолучение ссылок из источника...");
                List<String> links = source.getImageLinks();

                if (links.isEmpty()) {
                    System.out.println("Нет ссылок для скачивания");
                    return;
                }

                System.out.println("Найдено ссылок: " + links.size());


                ExecutorService executor = Executors.newFixedThreadPool(3);
                List<Future<Boolean>> results = new ArrayList<>();

                for (int i = 0; i < links.size(); i++) {
                    String url = links.get(i);
                    String fileName = generateFileName(url, i + 1);
                    String filePath = downloadFolder + File.separator + fileName;

                    Future<Boolean> future = executor.submit(() -> {
                        try {
                            System.out.println("Скачиваю: " + url);
                            return downloadFile(url, filePath);
                        } catch (Exception e) {
                            System.err.println("Ошибка: " + e.getMessage());
                            return false;
                        }
                    });

                    results.add(future);
                }


                int success = 0;
                for (int i = 0; i < results.size(); i++) {
                    try {
                        if (results.get(i).get()) {
                            success++;
                        }
                    } catch (Exception e) {
                        System.err.println("Ошибка при обработке ссылки " + (i + 1));
                    }
                }

                executor.shutdown();
                System.out.println("\nРезультат: " + success + "/" + links.size() + " успешно скачано");

            } catch (IOException e) {
                System.err.println("Ошибка получения ссылок: " + e.getMessage());
            }
        }


        private String generateFileName(String url, int index) {
            try {
                String path = new URL(url).getPath();
                if (path != null && !path.isEmpty()) {
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    if (!name.isEmpty() && name.contains(".")) {
                        return name;
                    }
                }
            } catch (Exception e) {

            }


            String ext = getExtensionFromUrl(url);
            return "image_" + index + "." + ext;
        }
    }


    private static boolean isImageLink(String url) {
        if (url == null || url.isEmpty()) return false;

        url = url.toLowerCase();
        return url.matches("^https?://.*\\.(jpg|jpeg|png|gif|bmp|webp|svg)(\\?.*)?$") ||
                url.contains("i.imgur.com") ||
                url.contains("images.");
    }


    private static String getExtensionFromUrl(String url) {
        url = url.toLowerCase();
        if (url.contains(".jpg") || url.contains(".jpeg")) return "jpg";
        if (url.contains(".png")) return "png";
        if (url.contains(".gif")) return "gif";
        if (url.contains(".bmp")) return "bmp";
        if (url.contains(".webp")) return "webp";
        if (url.contains(".svg")) return "svg";
        return "jpg"; // по умолчанию
    }


    private static String getProgressBar(int percent) {
        int bars = percent / 5;
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 20; i++) {
            sb.append(i < bars ? "#" : "-");
        }
        sb.append("]");
        return sb.toString();
    }



    public static void main(String[] args) {
        System.out.println("СКАЧИВАНИЕ ИЗОБРАЖЕНИЙ ИЗ РАЗНЫХ ИСТОЧНИКОВ\n");


        if (args.length > 0 && args[0].equalsIgnoreCase("file")) {

            if (args.length < 2) {
                System.out.println("Использование: java Imagedownload file <имя_файла>");
                return;
            }

            String filePath = args[1];
            FileSource source = new FileSource(filePath);
            ImageDownloadManager manager = new ImageDownloadManager("downloads_from_file");
            manager.downloadFromSource(source);

        } else {

            System.out.println("Выбран режим ввода с клавиатуры");
            System.out.println("(Для загрузки из файла используйте: java Imagedownload file links.txt)");
            System.out.println("----------------------------------------");

            KeyboardSource source = new KeyboardSource();
            ImageDownloadManager manager = new ImageDownloadManager("downloads_from_keyboard");
            manager.downloadFromSource(source);
        }

        System.out.println("\nПрограмма завершена. Проверьте папку downloads_*");
    }
}