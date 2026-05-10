package com.policyparse.qa;

import com.policyparse.domain.Policy;
import com.policyparse.llm.LlmClient;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Lightweight retrieval-augmented Q&A over a single policy. Splits the raw text into
 * overlapping chunks, ranks them by keyword overlap with the user's question, and asks
 * the LLM to answer using only those chunks. Returns the answer plus the chunk indices
 * used as citations.
 */
@Service
public class PolicyQaService {

    private static final Pattern STOPWORDS = Pattern.compile(
            "^(the|a|an|of|in|on|for|to|and|or|is|are|was|were|be|been|by|with|that|this|" +
                    "what|which|when|why|how|does|do|did|can|will|shall|should|i|me|my|" +
                    "you|your|it|its|as|at|from|but|not|no|if|so|than|then|out|over|under)$");

    private static final int CHUNK_SIZE = 700;
    private static final int CHUNK_OVERLAP = 100;
    private static final int TOP_K = 4;

    private final LlmClient llm;

    public PolicyQaService(LlmClient llm) {
        this.llm = llm;
    }

    public Map<String, Object> ask(Policy policy, String question) {
        if (question == null || question.isBlank()) {
            return Map.of("error", "question is required");
        }
        String text = policy.getRawText();
        if (text == null || text.isBlank()) {
            Map<String, Object> err = new HashMap<>();
            err.put("error", "policy text not yet extracted");
            err.put("extractionStatus", policy.getExtractionStatus());
            return err;
        }

        List<Chunk> chunks = chunk(text);
        Set<String> qTerms = terms(question);
        chunks.forEach(c -> c.score = overlap(c.terms, qTerms));
        List<Chunk> top = chunks.stream()
                .sorted(Comparator.comparingDouble((Chunk c) -> c.score).reversed())
                .limit(TOP_K)
                .filter(c -> c.score > 0)
                .toList();

        if (top.isEmpty()) {
            return Map.of(
                    "answer", "I could not find anything in this policy that addresses your question.",
                    "citations", List.of(),
                    "question", question);
        }

        StringBuilder ctx = new StringBuilder();
        List<Integer> citationIndices = new ArrayList<>();
        for (Chunk c : top) {
            ctx.append("[chunk #").append(c.index).append("]\n").append(c.text).append("\n\n");
            citationIndices.add(c.index);
        }

        String system = """
                You are an insurance policy assistant. Answer the user's question using ONLY the
                policy excerpts provided. If the excerpts do not contain the answer, say:
                "The policy excerpts do not contain a clear answer to that question."
                Be concrete and quote exact wording when relevant. Cite the chunk numbers like [#3].
                """;
        String user = "Question: " + question + "\n\nPolicy excerpts:\n" + ctx;
        String answer = llm.complete(system, user);

        return Map.of(
                "question", question,
                "answer", answer,
                "citations", citationIndices,
                "excerpts", top.stream().map(c -> Map.of(
                        "chunk", c.index,
                        "score", c.score,
                        "text", c.text.length() > 400 ? c.text.substring(0, 400) + "..." : c.text
                )).toList());
    }

    private List<Chunk> chunk(String text) {
        List<Chunk> out = new ArrayList<>();
        int idx = 0;
        for (int start = 0; start < text.length(); start += (CHUNK_SIZE - CHUNK_OVERLAP)) {
            int end = Math.min(text.length(), start + CHUNK_SIZE);
            String slice = text.substring(start, end);
            out.add(new Chunk(idx++, slice, terms(slice)));
            if (end == text.length()) break;
        }
        return out;
    }

    private Set<String> terms(String s) {
        Set<String> out = new HashSet<>();
        for (String w : s.toLowerCase().split("[^a-z0-9]+")) {
            if (w.length() < 3) continue;
            if (STOPWORDS.matcher(w).matches()) continue;
            out.add(w);
        }
        return out;
    }

    private double overlap(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int hits = 0;
        for (String t : b) if (a.contains(t)) hits++;
        return (double) hits / Math.sqrt(a.size() * b.size());
    }

    private static final class Chunk {
        final int index;
        final String text;
        final Set<String> terms;
        double score;
        Chunk(int index, String text, Set<String> terms) {
            this.index = index; this.text = text; this.terms = terms;
        }
    }
}
