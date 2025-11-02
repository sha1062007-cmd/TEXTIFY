import java.util.*;
import java.util.stream.Collectors;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.json.JSONObject;
import org.json.JSONArray;


public class QuizSummarizer {

    private static final String GEMINI_API_KEY = "AIzaSyDM_ZbVAa_yK1lUc9IOk2ihNnQEwkKS4OY";

    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);

        // Input text
        System.out.println("Enter your text (type END to finish):");
        StringBuilder sb = new StringBuilder();
        while (true) {
            String line = sc.nextLine();
            if (line.equalsIgnoreCase("END")) break;
            sb.append(line).append(" ");
        }

        // Summarize
        String summary = summarize(sb.toString(), 3);
        System.out.println("\n--- Summary ---");
        System.out.println(summary);

        // Generate quiz
        ArrayList<Question> quiz = generateQuiz(summary);

        // Conduct quiz
        int score = 0;
        System.out.println("\n=== Quiz Time ===");
        for (int i = 0; i < quiz.size(); i++) {
            Question q = quiz.get(i);
            System.out.println("Q" + (i + 1) + ": " + q.questionText);
            String userAns = sc.nextLine().trim();
            if (userAns.equalsIgnoreCase(q.answer)) {
                System.out.println("✅ Correct!\n");
                score++;
            } else {
                System.out.println("❌ Wrong. Correct Answer: " + q.answer + "\n");
            }
        }

        System.out.println("🎯 Your Score: " + score + "/" + quiz.size());
        sc.close();
    }

    // Simple summarizer
    public static String summarize(String text, int numSentences) {
        if (text.isBlank()) return "No text provided.";
        String[] sentencesArr = text.split("(?<=[.!?])\\s+");
        ArrayList<String> sentences = new ArrayList<>(Arrays.asList(sentencesArr));

        HashMap<String, Integer> wordFreq = new HashMap<>();
        for (String word : text.toLowerCase().split("\\W+")) {
            if (word.isBlank()) continue;
            wordFreq.put(word, wordFreq.getOrDefault(word, 0) + 1);
        }

        HashMap<String, Integer> sentenceScores = new HashMap<>();
        for (String sentence : sentences) {
            int score = 0;
            for (String word : sentence.toLowerCase().split("\\W+")) {
                score += wordFreq.getOrDefault(word, 0);
            }
            sentenceScores.put(sentence, score);
        }

        PriorityQueue<Map.Entry<String, Integer>> pq =
                new PriorityQueue<>((a, b) -> b.getValue() - a.getValue());
        pq.addAll(sentenceScores.entrySet());

        ArrayList<String> summarySentences = new ArrayList<>();
        for (int i = 0; i < numSentences && !pq.isEmpty(); i++) {
            summarySentences.add(pq.poll().getKey());
        }

        return sentences.stream()
                .filter(summarySentences::contains)
                .collect(Collectors.joining(" "));
    }

    // Generate quiz questions from summary
    public static ArrayList<Question> generateQuiz(String summary) {
        try {
            return generateQuizFromGemini(summary);
        } catch (Exception e) {
            e.printStackTrace();
            // Fallback to the old method if the API call fails
            return generateQuizLegacy(summary);
        }
    }

    public static ArrayList<Question> generateQuizFromGemini(String text) throws Exception {
        ArrayList<Question> quiz = new ArrayList<>();
        String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-pro:generateContent?key=" + GEMINI_API_KEY;

        HttpClient client = HttpClient.newHttpClient();
        String requestBody = "{\"contents\":[{\"parts\":[{\"text\": \"Create a quiz with 5 questions from the following text. Each question should have a clear question and a single correct answer. Format the output as a JSON array where each object has a 'question' and 'answer' field. Text: " + JSONObject.quote(text) + "\"}]}]}";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 200) {
            JSONObject jsonResponse = new JSONObject(response.body());
            JSONArray candidates = jsonResponse.getJSONArray("candidates");
            String content = candidates.getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
            
            // The response from Gemini might be a JSON string that needs to be parsed again
            JSONArray quizArray = new JSONArray(content);

            for (int i = 0; i < quizArray.length(); i++) {
                JSONObject questionObject = quizArray.getJSONObject(i);
                String questionText = questionObject.getString("question");
                String answerText = questionObject.getString("answer");
                quiz.add(new Question(questionText, answerText));
            }
        } else {
            System.out.println("Error from Gemini API: " + response.body());
        }

        return quiz;
    }

    // Old method for generating quiz questions
    public static ArrayList<Question> generateQuizLegacy(String summary) {
        ArrayList<Question> quiz = new ArrayList<>();
        String[] sentences = summary.split("(?<=[.!?])\\s+");

        for (String s : sentences) {
            String[] words = s.split("\\s+");
            if (words.length > 3) {
                // Remove a keyword (2nd or 3rd word) → fill in the blank
                String answer = words[2].replaceAll("[^a-zA-Z]", "");
                String qText = s.replaceFirst(words[2], "____");
                quiz.add(new Question(qText, answer));
            }
            if (quiz.size() >= 5) break; // limit to 5 questions
        }
        return quiz;
    }
}
