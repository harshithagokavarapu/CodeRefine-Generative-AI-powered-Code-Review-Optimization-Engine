# AI Code Review & Rewrite Agent (Java)

A desktop application that reviews and rewrites source code using AI, powered by the Groq API (Llama 3 models). Paste in any code snippet and get back a structured bug/security/performance review plus an optimized, commented rewrite — all in a clean, GitHub-style Swing UI.

This is a Java/Swing port of an original Python Streamlit app, built to run as a standalone desktop tool with no external dependencies beyond the JDK itself.

## Features

- 🐞 Detailed code review — bugs, security issues, performance, and best practices
- ✨ Automatic rewrite with fixes and clean comments
- ⚡ Choice of Groq models (70B for deeper logic fixes, 8B for faster syntax checks)
- 💾 Download the optimized code to a file
- 🎨 GitHub-light themed UI

## Requirements

- JDK 8 or newer ([Adoptium](https://adoptium.net/) is a good source if you need one)
- A free [Groq API key](https://console.groq.com)

## Setup

1. Clone the repo:
   ```bash
   git clone https://github.com/yourusername/ai-code-review-agent.git
   cd ai-code-review-agent
   ```

2. Add your API key. Open `Config.java` and replace the placeholder:
   ```java
   static final String GROQ_API_KEY = "your_actual_key_here";
   ```
   Alternatively, set the `GROQ_API_KEY` environment variable instead — the app checks that first and only falls back to `Config.java` if it isn't set.

3. Compile and run:
   ```bash
   javac CodeReviewAgent.java Config.java
   java CodeReviewAgent
   ```

## Project structure

```
.
├── CodeReviewAgent.java   # Main app: UI, HTTP calls, JSON parsing
├── Config.java            # Your API key (not committed — see below)
└── README.md
```

## Security note

`Config.java` holds a secret API key and is excluded from version control via `.gitignore`. If you fork or clone this repo, you'll need to create your own `Config.java` with your own key — it won't come with the repo.

## License

MIT (or your preferred license — update this section as needed)