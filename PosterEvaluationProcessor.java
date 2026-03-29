import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PosterEvaluationProcessor {

    private static final String CATEGORY_1 = "Best in Visual Design & Appearance";
    private static final String CATEGORY_2 = "Best in Presentation Skill";
    private static final String CATEGORY_3 = "Best in Research Depth & Technicality";
    private static final String CATEGORY_4 = "Best in Novelty & Real World Impact";

    public static void main(String[] args) {
        String inputPath = args.length > 0
                ? args[0]
                : "SYNTACS 2026 Poster Evaluation (Responses) - Form Responses 1.csv";
        String summaryPath = args.length > 1 ? args[1] : "poster_summary_sheet.csv";
        String shortlistPath = args.length > 2 ? args[2] : "poster_shortlists.txt";

        try {
            Map<String, PosterStats> statsByPoster = readAndAggregate(Path.of(inputPath));
            List<PosterSummaryRow> summaryRows = buildSummaryRows(statsByPoster);

            writeSummarySheet(Path.of(summaryPath), summaryRows);
            writeShortlists(Path.of(shortlistPath), summaryRows);

            System.out.println("Summary sheet written to: " + summaryPath);
            System.out.println("Shortlist report written to: " + shortlistPath);
        } catch (Exception ex) {
            System.err.println("Failed to process evaluation file: " + ex.getMessage());
            ex.printStackTrace();
            System.exit(1);
        }
    }

    private static Map<String, PosterStats> readAndAggregate(Path csvPath) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8)) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new IllegalArgumentException("Input CSV is empty.");
            }

            List<String> headers = parseCsvLine(headerLine);
            Map<String, Integer> indexByHeader = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                indexByHeader.put(headers.get(i).trim(), i);
            }

            int posterIdIndex = requireColumn(indexByHeader, "Poster ID");
            int visualIndex = requireColumn(indexByHeader, "Visual Design & Appearance");
            int presentationIndex = requireColumn(indexByHeader, "Presentation Skill");
            int researchIndex = requireColumn(indexByHeader, "Research Depth & Technicality");
            int noveltyIndex = requireColumn(indexByHeader, "Novelty & Real World Impact");
            int nominationIndex = requireColumn(indexByHeader, "Award Nomination");

            Map<String, PosterStats> statsByPoster = new LinkedHashMap<>();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }

                List<String> row = parseCsvLine(line);
                String posterId = getCell(row, posterIdIndex).trim();
                if (posterId.isEmpty()) {
                    continue;
                }

                int visual = parseScore(getCell(row, visualIndex));
                int presentation = parseScore(getCell(row, presentationIndex));
                int research = parseScore(getCell(row, researchIndex));
                int novelty = parseScore(getCell(row, noveltyIndex));
                int totalGrade = visual + presentation + research + novelty;
                PosterStats stats = statsByPoster.computeIfAbsent(posterId, k -> new PosterStats());
                String nominations = getCell(row, nominationIndex);
                int nominationCount = updateNominationCountsAndCount(stats.nominationCounts, nominations);

                double weightedTotalGrade = totalGrade + (nominationCount * 0.5);

                stats.entryCount++;
                stats.totalGradeSum += totalGrade;
                stats.weightedGradeSum += weightedTotalGrade;
            }

            return statsByPoster;
        }
    }

    private static List<PosterSummaryRow> buildSummaryRows(Map<String, PosterStats> statsByPoster) {
        List<PosterSummaryRow> rows = new ArrayList<>();
        for (Map.Entry<String, PosterStats> entry : statsByPoster.entrySet()) {
            String posterId = entry.getKey();
            PosterStats stats = entry.getValue();
            double average = stats.entryCount == 0 ? 0.0 : ((double) stats.totalGradeSum) / stats.entryCount;
            double weightedAverage = stats.entryCount == 0 ? 0.0 : stats.weightedGradeSum / stats.entryCount;
            rows.add(new PosterSummaryRow(posterId, average, weightedAverage, stats.nominationCounts.clone()));
        }

        rows.sort(Comparator.comparingInt(o -> parsePosterIdForSort(o.posterId)));
        return rows;
    }

    private static void writeSummarySheet(Path outputPath, List<PosterSummaryRow> rows) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("Poster ID,Average Grade,Category 1 Nominations,Category 2 Nominations,Category 3 Nominations,Category 4 Nominations");
            writer.newLine();

            for (PosterSummaryRow row : rows) {
                writer.write(escapeCsv(row.posterId));
                writer.write(',');
                writer.write(String.format("%.2f", row.averageGrade));
                writer.write(',');
                writer.write(Integer.toString(row.nominationCounts[0]));
                writer.write(',');
                writer.write(Integer.toString(row.nominationCounts[1]));
                writer.write(',');
                writer.write(Integer.toString(row.nominationCounts[2]));
                writer.write(',');
                writer.write(Integer.toString(row.nominationCounts[3]));
                writer.newLine();
            }
        }
    }

    private static void writeShortlists(Path outputPath, List<PosterSummaryRow> rows) throws IOException {
        List<PosterSummaryRow> byAverageDesc = new ArrayList<>(rows);
        byAverageDesc.sort((a, b) -> {
            int cmp = Double.compare(b.weightedAverageGrade, a.weightedAverageGrade);
            if (cmp != 0) {
                return cmp;
            }
            return Integer.compare(parsePosterIdForSort(a.posterId), parsePosterIdForSort(b.posterId));
        });

        List<PosterSummaryRow> topByAverage = selectTopWithTies(byAverageDesc, 10);
        Map<Integer, List<PosterSummaryRow>> categoryWinners = selectCategoryWinners(rows);

        try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
            writer.write("Shortlist 1: Top posters by weighted average grade (top 8 with tie handling)");
            writer.newLine();
            for (PosterSummaryRow row : topByAverage) {
                writer.write(String.format(
                        "Poster %s -> Weighted Average Grade: %.2f (Raw Average: %.2f)",
                        row.posterId,
                        row.weightedAverageGrade,
                        row.averageGrade));
                writer.newLine();
            }

            writer.newLine();
            writer.write("Shortlist 2: Category winners by nomination count");
            writer.newLine();
            for (int categoryIndex = 0; categoryIndex < 4; categoryIndex++) {
                writer.write("Category " + (categoryIndex + 1) + " Winners:");
                writer.newLine();
                List<PosterSummaryRow> winners = categoryWinners.getOrDefault(categoryIndex, Collections.emptyList());
                if (winners.isEmpty()) {
                    writer.write("  (No nominations)");
                    writer.newLine();
                    continue;
                }
                for (PosterSummaryRow row : winners) {
                    writer.write(String.format(
                            "  Poster %s -> Nominations: %d, Average Grade: %.2f",
                            row.posterId,
                            row.nominationCounts[categoryIndex],
                            row.averageGrade));
                    writer.newLine();
                }
            }
        }
    }

    private static List<PosterSummaryRow> selectTopWithTies(List<PosterSummaryRow> sortedRows, int topN) {
        if (sortedRows.isEmpty()) {
            return Collections.emptyList();
        }
        if (sortedRows.size() <= topN) {
            return new ArrayList<>(sortedRows);
        }

        double threshold = sortedRows.get(topN - 1).weightedAverageGrade;
        List<PosterSummaryRow> selected = new ArrayList<>();
        for (PosterSummaryRow row : sortedRows) {
            if (row.weightedAverageGrade >= threshold) {
                selected.add(row);
            }
        }
        return selected;
    }

    private static Map<Integer, List<PosterSummaryRow>> selectCategoryWinners(List<PosterSummaryRow> rows) {
        Map<Integer, List<PosterSummaryRow>> winnersByCategory = new HashMap<>();

        for (int categoryIndex = 0; categoryIndex < 4; categoryIndex++) {
            int max = Integer.MIN_VALUE;
            for (PosterSummaryRow row : rows) {
                max = Math.max(max, row.nominationCounts[categoryIndex]);
            }

            List<PosterSummaryRow> winners = new ArrayList<>();
            if (max > 0) {
                for (PosterSummaryRow row : rows) {
                    if (row.nominationCounts[categoryIndex] == max) {
                        winners.add(row);
                    }
                }
            }
            winnersByCategory.put(categoryIndex, winners);
        }

        return winnersByCategory;
    }

    private static int updateNominationCountsAndCount(int[] counts, String nominationsCell) {
        if (nominationsCell == null || nominationsCell.trim().isEmpty()) {
            return 0;
        }

        String[] rawNominations = nominationsCell.split(",");
        int recognizedCount = 0;
        for (String raw : rawNominations) {
            String nomination = raw.trim();
            if (nomination.isEmpty()) {
                continue;
            }

            int idx = categoryIndex(nomination);
            if (idx >= 0) {
                counts[idx]++;
                recognizedCount++;
            }
        }

        return recognizedCount;
    }

    private static int categoryIndex(String nomination) {
        if (nomination.equalsIgnoreCase(CATEGORY_1) || nomination.toLowerCase().contains("visual")) {
            return 0;
        }
        if (nomination.equalsIgnoreCase(CATEGORY_2) || nomination.toLowerCase().contains("presentation")) {
            return 1;
        }
        if (nomination.equalsIgnoreCase(CATEGORY_3) || nomination.toLowerCase().contains("research")) {
            return 2;
        }
        if (nomination.equalsIgnoreCase(CATEGORY_4) || nomination.toLowerCase().contains("novelty")) {
            return 3;
        }
        return -1;
    }

    private static int parseScore(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        return Integer.parseInt(trimmed);
    }

    private static String getCell(List<String> row, int index) {
        if (index < 0 || index >= row.size()) {
            return "";
        }
        return row.get(index);
    }

    private static int requireColumn(Map<String, Integer> indexByHeader, String columnName) {
        Integer idx = indexByHeader.get(columnName);
        if (idx == null) {
            throw new IllegalArgumentException("Missing required column: " + columnName);
        }
        return idx;
    }

    private static List<String> parseCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);

            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }

        cells.add(current.toString());
        return cells;
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }

        boolean mustQuote = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        if (!mustQuote) {
            return value;
        }

        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private static int parsePosterIdForSort(String posterId) {
        try {
            return Integer.parseInt(posterId.trim());
        } catch (NumberFormatException ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private static class PosterStats {
        int entryCount;
        int totalGradeSum;
        double weightedGradeSum;
        int[] nominationCounts = new int[4];
    }

    private static class PosterSummaryRow {
        final String posterId;
        final double averageGrade;
        final double weightedAverageGrade;
        final int[] nominationCounts;

        PosterSummaryRow(String posterId, double averageGrade, double weightedAverageGrade, int[] nominationCounts) {
            this.posterId = posterId;
            this.averageGrade = averageGrade;
            this.weightedAverageGrade = weightedAverageGrade;
            this.nominationCounts = nominationCounts;
        }
    }
}