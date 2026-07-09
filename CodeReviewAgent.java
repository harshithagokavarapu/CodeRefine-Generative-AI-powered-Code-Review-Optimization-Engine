import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.io.File;
import java.io.FileWriter;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI Code Review & Rewrite Agent - Java/Swing port of the original Streamlit app.
 *
 * Calls the Groq chat-completions API (OpenAI-compatible) directly via
 * java.net.http.HttpClient, so no external HTTP or JSON dependency is required.
 *
 * The Groq API key is read from the GROQ_API_KEY environment variable, or,
 * if absent, requested once via a dialog at startup.
 *
 * Written using classic Java syntax (no pattern-matching instanceof, no
 * switch expressions) so it compiles on Java 11 and above without needing
 * a bleeding-edge JDK.
 */
public class CodeReviewAgent extends JFrame {

    // ---- GitHub-light palette (mirrors the original Streamlit CSS) ----
    private static final Color BG          = new Color(0xF6, 0xF8, 0xFA);
    private static final Color PANEL_BG    = Color.WHITE;
    private static final Color TEXT_DARK   = new Color(0x24, 0x29, 0x2F);
    private static final Color TEXT_MUTED  = new Color(0x57, 0x60, 0x6A);
    private static final Color BORDER      = new Color(0xD0, 0xD7, 0xDE);
    private static final Color GREEN       = new Color(0x2D, 0xA4, 0x4E);
    private static final Color GREEN_HOVER = new Color(0x2C, 0x97, 0x4B);

    private static final String[] AVAILABLE_MODELS = {
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant"
    };
    private static final String[] LANGUAGES = {
            "Python", "JavaScript", "Java", "C++", "C#", "Other"
    };

    private final JComboBox<String> modelBox   = new JComboBox<String>(AVAILABLE_MODELS);
    private final JComboBox<String> languageBox = new JComboBox<String>(LANGUAGES);
    private final JTextArea codeInput = new JTextArea();
    private final JButton analyzeButton = new JButton("\uD83D\uDE80 Analyze & Optimize Code");
    private final JLabel statusLabel = new JLabel(" ");

    private final JTextArea reviewOutput = new JTextArea();
    private final JTextArea rewriteOutput = new JTextArea();
    private final JButton downloadButton = new JButton("\uD83D\uDCBE Download Code");
    private final JTabbedPane resultsTabs = new JTabbedPane();

    private String groqApiKey;

    public CodeReviewAgent() {
        super("AI Code Review & Rewrite Agent");
        this.groqApiKey = resolveApiKey();

        getContentPane().setBackground(BG);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1100, 800);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(0, 10));

        add(buildHeader(), BorderLayout.NORTH);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildSidebarWrapper(), BorderLayout.EAST);

        analyzeButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                onAnalyze();
            }
        });
        downloadButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                onDownload();
            }
        });
        downloadButton.setEnabled(false);
    }

    // ---------------------------------------------------------------
    // UI construction
    // ---------------------------------------------------------------

    private JComponent buildHeader() {
        JPanel panel = new JPanel();
        panel.setBackground(BG);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(16, 16, 8, 16));

        JLabel title = new JLabel("\u26A1 AI Code Review Agent", SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 28));
        title.setForeground(TEXT_DARK);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel("Instant Debugging & Optimization", SwingConstants.CENTER);
        subtitle.setForeground(TEXT_MUTED);
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        panel.add(title);
        panel.add(Box.createVerticalStrut(4));
        panel.add(subtitle);
        panel.add(Box.createVerticalStrut(8));
        panel.add(new JSeparator());
        return panel;
    }

    private JComponent buildCenter() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(BG);
        panel.setBorder(new EmptyBorder(0, 16, 16, 8));

        JLabel inputLabel = new JLabel("\uD83D\uDCE5 Paste Your Source Code");
        inputLabel.setFont(inputLabel.getFont().deriveFont(Font.BOLD, 16f));
        inputLabel.setForeground(TEXT_DARK);

        codeInput.setLineWrap(false);
        codeInput.setFont(new Font("Monospaced", Font.PLAIN, 13));
        codeInput.setBorder(new EmptyBorder(8, 8, 8, 8));
        JScrollPane codeScroll = new JScrollPane(codeInput);
        codeScroll.setBorder(new LineBorder(BORDER, 1));
        codeScroll.setPreferredSize(new Dimension(600, 320));

        analyzeButton.setBackground(GREEN);
        analyzeButton.setForeground(Color.WHITE);
        analyzeButton.setFont(analyzeButton.getFont().deriveFont(Font.BOLD, 14f));
        analyzeButton.setFocusPainted(false);
        analyzeButton.setBorder(new LineBorder(GREEN_HOVER, 1));
        analyzeButton.setPreferredSize(new Dimension(200, 42));

        statusLabel.setForeground(TEXT_MUTED);

        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(BG);
        top.add(inputLabel, BorderLayout.NORTH);
        top.add(codeScroll, BorderLayout.CENTER);

        JPanel buttonRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttonRow.setBackground(BG);
        buttonRow.add(analyzeButton);
        buttonRow.add(statusLabel);

        JPanel inputSection = new JPanel(new BorderLayout());
        inputSection.setBackground(BG);
        inputSection.add(top, BorderLayout.CENTER);
        inputSection.add(buttonRow, BorderLayout.SOUTH);

        // Results area
        reviewOutput.setEditable(false);
        reviewOutput.setLineWrap(true);
        reviewOutput.setWrapStyleWord(true);
        reviewOutput.setFont(new Font("SansSerif", Font.PLAIN, 13));
        reviewOutput.setBorder(new EmptyBorder(10, 10, 10, 10));

        rewriteOutput.setEditable(false);
        rewriteOutput.setFont(new Font("Monospaced", Font.PLAIN, 13));
        rewriteOutput.setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel rewritePanel = new JPanel(new BorderLayout());
        rewritePanel.setBackground(PANEL_BG);
        rewritePanel.add(new JScrollPane(rewriteOutput), BorderLayout.CENTER);
        JPanel downloadRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        downloadRow.setBackground(PANEL_BG);
        downloadButton.setBackground(GREEN);
        downloadButton.setForeground(Color.WHITE);
        downloadButton.setFocusPainted(false);
        downloadRow.add(downloadButton);
        rewritePanel.add(downloadRow, BorderLayout.SOUTH);

        resultsTabs.addTab("\uD83D\uDCCA Review Report", new JScrollPane(reviewOutput));
        resultsTabs.addTab("\u2728 Optimized Rewrite", rewritePanel);
        resultsTabs.setBorder(new LineBorder(BORDER, 1));
        resultsTabs.setVisible(false);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setBackground(BG);
        center.add(inputSection, BorderLayout.NORTH);
        center.add(resultsTabs, BorderLayout.CENTER);

        panel.add(center, BorderLayout.CENTER);
        return panel;
    }

    private JComponent buildSidebarWrapper() {
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(BG);
        wrap.setBorder(new EmptyBorder(16, 0, 16, 16));
        wrap.add(buildSidebar(), BorderLayout.NORTH);
        wrap.setPreferredSize(new Dimension(280, 0));
        return wrap;
    }

    private JComponent buildSidebar() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(PANEL_BG);
        panel.setBorder(new javax.swing.border.CompoundBorder(
                new LineBorder(BORDER, 1), new EmptyBorder(16, 16, 16, 16)));

        JLabel header = new JLabel("\u2699\uFE0F Configuration");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 15f));
        header.setForeground(TEXT_DARK);

        JLabel modelLabel = new JLabel("Select Groq Model");
        modelLabel.setForeground(TEXT_DARK);
        JLabel langLabel = new JLabel("Programming Language");
        langLabel.setForeground(TEXT_DARK);

        JTextArea tip = new JTextArea(
                "70B is better for fixing logic bugs, while 8B is faster for simple syntax checks.");
        tip.setEditable(false);
        tip.setLineWrap(true);
        tip.setWrapStyleWord(true);
        tip.setBackground(new Color(0xDD, 0xF4, 0xFF));
        tip.setForeground(TEXT_DARK);
        tip.setBorder(new EmptyBorder(8, 8, 8, 8));
        tip.setFont(tip.getFont().deriveFont(12f));

        panel.add(header);
        panel.add(Box.createVerticalStrut(12));
        panel.add(modelLabel);
        panel.add(modelBox);
        panel.add(Box.createVerticalStrut(12));
        panel.add(langLabel);
        panel.add(languageBox);
        panel.add(Box.createVerticalStrut(12));
        panel.add(new JSeparator());
        panel.add(Box.createVerticalStrut(12));
        panel.add(tip);

        Component[] children = panel.getComponents();
        for (int i = 0; i < children.length; i++) {
            Component c = children[i];
            if (c instanceof JComponent) {
                ((JComponent) c).setAlignmentX(Component.LEFT_ALIGNMENT);
            }
        }
        return panel;
    }

    // ---------------------------------------------------------------
    // API key handling
    // ---------------------------------------------------------------

    private String resolveApiKey() {
        String key = System.getenv("GROQ_API_KEY");
        if (key != null && key.trim().length() > 0) return key;
        return Config.GROQ_API_KEY;
    }

    // ---------------------------------------------------------------
    // Core action: run both prompts against Groq, same as the
    // original Streamlit "Analyze & Optimize" button handler.
    // ---------------------------------------------------------------

    private void onAnalyze() {
        final String code = codeInput.getText();
        if (code == null || code.trim().length() == 0) {
            JOptionPane.showMessageDialog(this, "Please paste some code first!",
                    "Missing input", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (groqApiKey == null || groqApiKey.trim().length() == 0) {
            JOptionPane.showMessageDialog(this, "No GROQ_API_KEY configured.",
                    "Missing API key", JOptionPane.ERROR_MESSAGE);
            return;
        }

        final String model = (String) modelBox.getSelectedItem();
        final String language = (String) languageBox.getSelectedItem();

        analyzeButton.setEnabled(false);
        statusLabel.setText("\u26A1 Processing at lightning speed...");
        resultsTabs.setVisible(false);
        downloadButton.setEnabled(false);

        final String reviewPrompt =
                "Perform a detailed review of this " + language + " code. " +
                "Use structure: ## Bugs, ## Security, ## Performance, ## Best Practices. " +
                "CODE: " + code;

        final String rewritePrompt =
                "Rewrite and fully optimize this " + language + " code. " +
                "Fix all logic errors and add clean comments. " +
                "Return ONLY the code in a markdown block. CODE: " + code;

        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            String analysis;
            String rewrite;

            @Override
            protected Void doInBackground() {
                analysis = callGroq(model, reviewPrompt);
                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                rewrite = callGroq(model, rewritePrompt);
                return null;
            }

            @Override
            protected void done() {
                analyzeButton.setEnabled(true);
                statusLabel.setText(" ");
                if (analysis != null && rewrite != null) {
                    reviewOutput.setText(analysis);
                    reviewOutput.setCaretPosition(0);
                    rewriteOutput.setText(extractCodeBlock(rewrite));
                    rewriteOutput.setCaretPosition(0);
                    resultsTabs.setVisible(true);
                    downloadButton.setEnabled(true);
                }
            }
        };
        worker.execute();
    }

    /** Strips a leading/trailing ```lang fenced code block if present. */
    private static String extractCodeBlock(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                String body = trimmed.substring(firstNewline + 1);
                int lastFence = body.lastIndexOf("```");
                if (lastFence != -1) {
                    return body.substring(0, lastFence).trim();
                }
            }
        }
        return trimmed;
    }

    private void onDownload() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("optimized_" + (System.currentTimeMillis() / 1000) + ".txt"));
        int result = chooser.showSaveDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            FileWriter writer = null;
            try {
                writer = new FileWriter(chooser.getSelectedFile());
                writer.write(rewriteOutput.getText());
                JOptionPane.showMessageDialog(this, "Saved successfully.");
            } catch (Exception e) {
                JOptionPane.showMessageDialog(this, "Failed to save file: " + e.getMessage(),
                        "Save error", JOptionPane.ERROR_MESSAGE);
            } finally {
                if (writer != null) {
                    try { writer.close(); } catch (Exception ignored) {}
                }
            }
        }
    }

    // ---------------------------------------------------------------
    // Groq API call (equivalent to the Python `call_groq` function)
    // ---------------------------------------------------------------

    private String callGroq(String model, String prompt) {
        HttpURLConnection conn = null;
        try {
            Map<String, Object> systemMsg = new HashMap<String, Object>();
            systemMsg.put("role", "system");
            systemMsg.put("content", "You are a world-class Senior Software Engineer.");

            Map<String, Object> userMsg = new HashMap<String, Object>();
            userMsg.put("role", "user");
            userMsg.put("content", prompt);

            List<Object> messages = new ArrayList<Object>();
            messages.add(systemMsg);
            messages.add(userMsg);

            String requestBody = Json.object(
                    "model", model,
                    "temperature", 0.3,
                    "max_tokens", 2048,
                    "messages", messages
            );

            URL url = new URL("https://api.groq.com/openai/v1/chat/completions");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Authorization", "Bearer " + groqApiKey);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setDoOutput(true);

            byte[] bodyBytes = requestBody.getBytes(StandardCharsets.UTF_8);
            OutputStream os = conn.getOutputStream();
            try {
                os.write(bodyBytes);
                os.flush();
            } finally {
                os.close();
            }

            int status = conn.getResponseCode();

            InputStream stream = (status >= 200 && status < 400)
                    ? conn.getInputStream()
                    : conn.getErrorStream();
            String responseBody = readAll(stream);

            if (status == 429) {
                showErrorLater("\uD83D\uDEA8 Groq rate limit reached! Please wait 30-60 seconds.");
                return null;
            }
            if (status >= 400) {
                showErrorLater("\u26A0\uFE0F API Error (" + status + "): " + responseBody);
                return null;
            }

            Object parsed = Json.parse(responseBody);
            return Json.digPath(parsed, "choices", Integer.valueOf(0), "message", "content");
        } catch (Exception e) {
            showErrorLater("\u26A0\uFE0F API Error: " + e.getMessage());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            reader.close();
        }
        return sb.toString();
    }

    private void showErrorLater(final String message) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                JOptionPane.showMessageDialog(CodeReviewAgent.this, message, "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                new CodeReviewAgent().setVisible(true);
            }
        });
    }

    // =================================================================
    // Nested helper: minimal, dependency-free JSON writer + parser.
    // Only the subset needed to build a Groq chat-completions request
    // body and read a chat-completions response is exercised, but the
    // parser itself is a general recursive-descent JSON parser
    // (objects, arrays, strings, numbers, booleans, null).
    //
    // Written with plain if/else and traditional switch statements so
    // it compiles on Java 11+ without relying on newer switch/pattern
    // matching syntax.
    // =================================================================
    static final class Json {

        private Json() {}

        // ---------------------------------------------------------------
        // Writing
        // ---------------------------------------------------------------

        /** Builds a JSON object string from alternating key/value pairs. */
        static String object(Object... kv) {
            Map<String, Object> map = new LinkedHashMap<String, Object>();
            for (int i = 0; i < kv.length; i += 2) {
                map.put((String) kv[i], kv[i + 1]);
            }
            StringBuilder sb = new StringBuilder();
            write(map, sb);
            return sb.toString();
        }

        @SuppressWarnings("unchecked")
        private static void write(Object value, StringBuilder sb) {
            if (value == null) {
                sb.append("null");
            } else if (value instanceof String) {
                writeString((String) value, sb);
            } else if (value instanceof Number || value instanceof Boolean) {
                sb.append(value);
            } else if (value instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) value;
                sb.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    if (!first) sb.append(',');
                    first = false;
                    writeString(String.valueOf(e.getKey()), sb);
                    sb.append(':');
                    write(e.getValue(), sb);
                }
                sb.append('}');
            } else if (value instanceof List) {
                List<?> list = (List<?>) value;
                sb.append('[');
                boolean first = true;
                for (Object item : list) {
                    if (!first) sb.append(',');
                    first = false;
                    write(item, sb);
                }
                sb.append(']');
            } else {
                writeString(value.toString(), sb);
            }
        }

        private static void writeString(String s, StringBuilder sb) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                }
            }
            sb.append('"');
        }

        // ---------------------------------------------------------------
        // Parsing
        // ---------------------------------------------------------------

        /** Parses a JSON document into Map/List/String/Double/Boolean/null. */
        static Object parse(String text) {
            Parser p = new Parser(text);
            Object result = p.parseValue();
            p.skipWhitespace();
            return result;
        }

        /**
         * Navigates a parsed JSON structure. Each path element is either a
         * String (map key) or an Integer (list index). Returns the final
         * value's toString(), or null if any step is missing/invalid.
         */
        static String digPath(Object root, Object... path) {
            Object current = root;
            for (int i = 0; i < path.length; i++) {
                Object step = path[i];
                if (current == null) return null;
                if (step instanceof String) {
                    if (!(current instanceof Map)) return null;
                    current = ((Map<?, ?>) current).get(step);
                } else if (step instanceof Integer) {
                    int idx = ((Integer) step).intValue();
                    if (!(current instanceof List)) return null;
                    List<?> list = (List<?>) current;
                    if (idx < 0 || idx >= list.size()) return null;
                    current = list.get(idx);
                }
            }
            return current == null ? null : current.toString();
        }

        private static final class Parser {
            private final String s;
            private int pos;

            Parser(String s) {
                this.s = s;
                this.pos = 0;
            }

            void skipWhitespace() {
                while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
            }

            Object parseValue() {
                skipWhitespace();
                if (pos >= s.length()) throw new IllegalStateException("Unexpected end of JSON");
                char c = s.charAt(pos);
                if (c == '{') return parseObject();
                if (c == '[') return parseArray();
                if (c == '"') return parseString();
                if (c == 't' || c == 'f') return parseBoolean();
                if (c == 'n') return parseNull();
                return parseNumber();
            }

            Map<String, Object> parseObject() {
                Map<String, Object> map = new LinkedHashMap<String, Object>();
                pos++; // {
                skipWhitespace();
                if (peek() == '}') { pos++; return map; }
                while (true) {
                    skipWhitespace();
                    String key = parseString();
                    skipWhitespace();
                    expect(':');
                    Object value = parseValue();
                    map.put(key, value);
                    skipWhitespace();
                    char c = s.charAt(pos);
                    if (c == ',') { pos++; continue; }
                    if (c == '}') { pos++; break; }
                    throw new IllegalStateException("Malformed object at " + pos);
                }
                return map;
            }

            List<Object> parseArray() {
                List<Object> list = new ArrayList<Object>();
                pos++; // [
                skipWhitespace();
                if (peek() == ']') { pos++; return list; }
                while (true) {
                    Object value = parseValue();
                    list.add(value);
                    skipWhitespace();
                    char c = s.charAt(pos);
                    if (c == ',') { pos++; continue; }
                    if (c == ']') { pos++; break; }
                    throw new IllegalStateException("Malformed array at " + pos);
                }
                return list;
            }

            String parseString() {
                skipWhitespace();
                expect('"');
                StringBuilder sb = new StringBuilder();
                while (true) {
                    char c = s.charAt(pos++);
                    if (c == '"') break;
                    if (c == '\\') {
                        char esc = s.charAt(pos++);
                        switch (esc) {
                            case '"':
                                sb.append('"');
                                break;
                            case '\\':
                                sb.append('\\');
                                break;
                            case '/':
                                sb.append('/');
                                break;
                            case 'n':
                                sb.append('\n');
                                break;
                            case 't':
                                sb.append('\t');
                                break;
                            case 'r':
                                sb.append('\r');
                                break;
                            case 'b':
                                sb.append('\b');
                                break;
                            case 'f':
                                sb.append('\f');
                                break;
                            case 'u':
                                String hex = s.substring(pos, pos + 4);
                                sb.append((char) Integer.parseInt(hex, 16));
                                pos += 4;
                                break;
                            default:
                                sb.append(esc);
                        }
                    } else {
                        sb.append(c);
                    }
                }
                return sb.toString();
            }

            Boolean parseBoolean() {
                if (s.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
                if (s.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
                throw new IllegalStateException("Malformed boolean at " + pos);
            }

            Object parseNull() {
                if (s.startsWith("null", pos)) { pos += 4; return null; }
                throw new IllegalStateException("Malformed null at " + pos);
            }

            Double parseNumber() {
                int start = pos;
                while (pos < s.length() && "-+.eE0123456789".indexOf(s.charAt(pos)) >= 0) pos++;
                return Double.parseDouble(s.substring(start, pos));
            }

            char peek() {
                return s.charAt(pos);
            }

            void expect(char c) {
                if (s.charAt(pos) != c) {
                    throw new IllegalStateException("Expected '" + c + "' at " + pos);
                }
                pos++;
            }
        }
    }
}