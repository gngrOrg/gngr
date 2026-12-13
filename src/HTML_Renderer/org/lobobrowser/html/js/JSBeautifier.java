package org.lobobrowser.html.js;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Zero-dependency, lexical JavaScript beautifier that preserves non-whitespace
 * tokens verbatim and inserts formatting whitespace only at ASI-safe points.
 */
public final class JSBeautifier {
  private static final String INDENT_UNIT = "  ";

  private enum TokenType {
    NONE,
    IDENTIFIER,
    KEYWORD,
    NUMBER,
    STRING,
    REGEX,
    TEMPLATE_COMPLETE,
    TEMPLATE_HEAD,
    TEMPLATE_MIDDLE,
    TEMPLATE_TAIL,
    LINE_COMMENT,
    BLOCK_COMMENT,
    LBRACE,
    RBRACE,
    LPAREN,
    RPAREN,
    LBRACKET,
    RBRACKET,
    SEMICOLON,
    COMMA,
    DOT,
    OPTIONAL_CHAIN,
    COLON,
    QUESTION,
    ARROW,
    SPREAD,
    INC_DEC,
    UNARY_ONLY_OP,
    PLUS_MINUS,
    ASSIGN_OP,
    BINARY_OP
  }

  private enum BraceKind {
    BLOCK,
    OBJECT,
    SWITCH,
    TEMPLATE_EXPR
  }

  private enum ParenKind {
    NORMAL,
    FOR_HEADER,
    CONTROL_COND,
    SWITCH_COND
  }

  private static final class BraceFrame {
    final BraceKind kind;
    final int indentBefore;
    final int parenBracketDepthAtOpen;
    final boolean empty;
    final boolean doBlock;
    final int savedTernary;
    boolean inCaseBody;

    BraceFrame(final BraceKind kind, final int indentBefore, final int parenBracketDepthAtOpen,
        final boolean empty, final boolean doBlock, final int savedTernary) {
      this.kind = kind;
      this.indentBefore = indentBefore;
      this.parenBracketDepthAtOpen = parenBracketDepthAtOpen;
      this.empty = empty;
      this.doBlock = doBlock;
      this.savedTernary = savedTernary;
    }
  }

  private static final class ParenFrame {
    final ParenKind kind;
    final int savedTernary;

    ParenFrame(final ParenKind kind, final int savedTernary) {
      this.kind = kind;
      this.savedTernary = savedTernary;
    }
  }

  private static final class Token {
    final TokenType type;
    final String text;
    final boolean hadWhitespaceBefore;
    final boolean hadNewlineBefore;
    final boolean blankLineBefore;

    Token(final TokenType type, final String text, final boolean hadWhitespaceBefore,
        final boolean hadNewlineBefore, final boolean blankLineBefore) {
      this.type = type;
      this.text = text;
      this.hadWhitespaceBefore = hadWhitespaceBefore;
      this.hadNewlineBefore = hadNewlineBefore;
      this.blankLineBefore = blankLineBefore;
    }

    boolean isComment() {
      return type == TokenType.LINE_COMMENT || type == TokenType.BLOCK_COMMENT;
    }
  }

  private static final Set<String> KEYWORDS = Set.of(
      "await", "break", "case", "catch", "class", "const", "continue",
      "debugger", "default", "delete", "do", "else", "export", "extends",
      "finally", "for", "function", "if", "import", "in", "instanceof",
      "let", "new", "of", "return", "static", "super", "switch", "this",
      "throw", "try", "typeof", "var", "void", "while", "with", "yield"
  );

  private static final Set<String> EXPR_INTRODUCING_KEYWORDS = Set.of(
      "return", "throw", "case", "delete", "void", "typeof", "yield", "await",
      "in", "instanceof", "new", "of", "else", "do", "export", "default"
  );

  private static final Set<String> CONTROL_PAREN_KEYWORDS = Set.of(
      "if", "while", "with"
  );

  private static final Set<String> SPACE_BEFORE_LPAREN_KEYWORDS = Set.of(
      "if", "for", "while", "switch", "catch", "with",
      "return", "throw", "case", "delete", "void", "typeof", "yield", "await",
      "in", "instanceof", "new", "of", "else", "do", "export", "default"
  );

  private static final Set<String> BLOCK_PRECEDING_KEYWORDS = Set.of(
      "else", "try", "finally", "do", "catch", "static"
  );

  private static final Set<String> BLOCK_CONTINUATION_KEYWORDS = Set.of(
      "else", "catch", "finally", "instanceof", "in"
  );

  private static final Set<String> KEYWORD_BINARY_OPS = Set.of(
      "in", "instanceof", "of"
  );

  private static final Set<String> KEYWORD_PREFIX_OPS = Set.of(
      "delete", "void", "typeof", "new", "await", "yield", "throw", "return", "case"
  );

  private static final String[] FOUR_CHAR_OPS = { ">>>=" };

  private static final String[] THREE_CHAR_OPS = {
      "===", "!==", ">>>", "<<=", ">>=", "**=", "&&=", "||=", "??=", "..."
  };

  private static final String[] TWO_CHAR_OPS = {
      "=>", "==", "!=", "<=", ">=", "++", "--", "<<", ">>", "**",
      "&&", "||", "??", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^="
  };

  private JSBeautifier() {
  }

  /**
   * Formats JavaScript source code with 2-space indentation and ASI-safe line breaks.
   *
   * @param source input JavaScript text (may be {@code null} or empty)
   * @return beautified JavaScript text, or {@code source} unchanged if null/empty
   */
  public static String beautify(final String source) {
    if (source == null || source.isEmpty()) {
      return source;
    }
    return new Formatter(source).format();
  }

  private static final class Lexer {
    private final String src;
    private final int len;
    private int pos;
    private final Deque<BraceKind> lexBraceStack = new ArrayDeque<>();
    private final Deque<ParenKind> lexParenStack = new ArrayDeque<>();
    private final Deque<Integer> lexBraceTernaryStack = new ArrayDeque<>();
    private final Deque<Integer> lexParenTernaryStack = new ArrayDeque<>();
    private final Deque<Integer> lexBracketTernaryStack = new ArrayDeque<>();
    private TokenType prevNonCommentType = TokenType.NONE;
    private String prevNonCommentText = "";
    private BraceKind lastClosedBraceKind = BraceKind.BLOCK;
    private ParenKind lastClosedParenKind = ParenKind.NORMAL;
    private boolean pendingBraceClassification;
    private boolean expectingClassBody;
    private int classHeaderDepth = -1;
    private int ternaryDepth;
    private boolean inCaseHeader;
    private int caseStartTernaryDepth;
    private boolean atLineStart = true;

    Lexer(final String src) {
      this.src = src;
      this.len = src.length();
    }

    List<Token> tokenize() {
      final List<Token> tokens = new ArrayList<>();
      while (pos < len) {
        final int wsStart = pos;
        int newlineCount = 0;
        while (pos < len && isWhitespace(src.charAt(pos))) {
          final char c = src.charAt(pos);
          if (isLineTerminator(c)) {
            newlineCount++;
            if (c == '\r' && pos + 1 < len && src.charAt(pos + 1) == '\n') {
              pos += 2;
            } else {
              pos++;
            }
          } else {
            pos++;
          }
        }
        if (pos >= len) {
          break;
        }
        final boolean hadWhitespace = pos > wsStart;
        final boolean hadNewline = newlineCount > 0;
        final boolean blankLine = newlineCount >= 2;
        if (hadNewline) {
          atLineStart = true;
        }

        final Token tok = readNextToken(hadWhitespace, hadNewline, blankLine);
        tokens.add(tok);
        if (!tok.isComment()) {
          atLineStart = false;
          updateLexState(tok);
        } else if (tok.type == TokenType.BLOCK_COMMENT && containsLineTerminator(tok.text)) {
          atLineStart = true;
        }
      }
      return tokens;
    }

    private Token readNextToken(final boolean hadWs, final boolean hadNl, final boolean blankNl) {
      final char c = src.charAt(pos);

      // Shebang at start of script
      if (pos == 0 && c == '#' && pos + 1 < len && src.charAt(pos + 1) == '!') {
        final int start = pos;
        pos += 2;
        while (pos < len && !isLineTerminator(src.charAt(pos))) {
          pos++;
        }
        return new Token(TokenType.LINE_COMMENT, src.substring(start, pos), hadWs, hadNl, blankNl);
      }

      // Comments and '/' / '/=' / regex literal
      if (c == '/') {
        if (pos + 1 < len) {
          final char next = src.charAt(pos + 1);
          if (next == '/') {
            final int start = pos;
            pos += 2;
            while (pos < len && !isLineTerminator(src.charAt(pos))) {
              pos++;
            }
            return new Token(TokenType.LINE_COMMENT, src.substring(start, pos), hadWs, hadNl, blankNl);
          }
          if (next == '*') {
            final int start = pos;
            pos += 2;
            while (pos < len) {
              if (src.charAt(pos) == '*' && pos + 1 < len && src.charAt(pos + 1) == '/') {
                pos += 2;
                break;
              }
              pos++;
            }
            return new Token(TokenType.BLOCK_COMMENT, src.substring(start, pos), hadWs, hadNl, blankNl);
          }
        }
        if (isRegexAllowed()) {
          final String regex = tryScanRegex();
          if (regex != null) {
            return new Token(TokenType.REGEX, regex, hadWs, hadNl, blankNl);
          }
        }
        if (pos + 1 < len && src.charAt(pos + 1) == '=') {
          pos += 2;
          return new Token(TokenType.ASSIGN_OP, "/=", hadWs, hadNl, blankNl);
        }
        pos++;
        return new Token(TokenType.BINARY_OP, "/", hadWs, hadNl, blankNl);
      }

      // HTML open comment '<!--' (ECMAScript Annex B / Rhino single-line comment)
      if (c == '<' && pos + 3 < len
          && src.charAt(pos + 1) == '!'
          && src.charAt(pos + 2) == '-'
          && src.charAt(pos + 3) == '-') {
        final int start = pos;
        pos += 4;
        while (pos < len && !isLineTerminator(src.charAt(pos))) {
          pos++;
        }
        return new Token(TokenType.LINE_COMMENT, src.substring(start, pos), hadWs, hadNl, blankNl);
      }

      // HTML close comment '-->' at start of line (ECMAScript Annex B / Rhino single-line comment)
      if (atLineStart && c == '-' && pos + 2 < len
          && src.charAt(pos + 1) == '-'
          && src.charAt(pos + 2) == '>') {
        final int start = pos;
        pos += 3;
        while (pos < len && !isLineTerminator(src.charAt(pos))) {
          pos++;
        }
        return new Token(TokenType.LINE_COMMENT, src.substring(start, pos), hadWs, hadNl, blankNl);
      }

      // String literals
      if (c == '\'' || c == '"') {
        return new Token(TokenType.STRING, scanQuotedString(c), hadWs, hadNl, blankNl);
      }

      // Template literal start
      if (c == '`') {
        return scanTemplateLiteral(true, hadWs, hadNl, blankNl);
      }

      // Template literal continuation when closing '}' of ${...}
      if (c == '}' && lexBraceStack.peek() == BraceKind.TEMPLATE_EXPR) {
        lexBraceStack.pop();
        return scanTemplateLiteral(false, hadWs, hadNl, blankNl);
      }

      // Numbers (including leading-dot decimals like .5)
      if (isAsciiDigit(c) || (c == '.' && pos + 1 < len && isAsciiDigit(src.charAt(pos + 1)))) {
        return new Token(TokenType.NUMBER, scanNumber(), hadWs, hadNl, blankNl);
      }

      // Private identifier (#foo) or identifier / keyword
      if (c == '#' && pos + 1 < len && isIdentStart(src.charAt(pos + 1), pos + 1)) {
        final int start = pos;
        pos++;
        scanIdentifierBody();
        return new Token(TokenType.IDENTIFIER, src.substring(start, pos), hadWs, hadNl, blankNl);
      }
      if (isIdentStart(c, pos)) {
        final int start = pos;
        scanIdentifierBody();
        final String word = src.substring(start, pos);
        final boolean isProp = prevNonCommentType == TokenType.DOT || prevNonCommentType == TokenType.OPTIONAL_CHAIN;
        final TokenType type = (!isProp && KEYWORDS.contains(word)) ? TokenType.KEYWORD : TokenType.IDENTIFIER;
        return new Token(type, word, hadWs, hadNl, blankNl);
      }

      // Punctuators & operators (longest match first)
      for (final String op : FOUR_CHAR_OPS) {
        if (src.startsWith(op, pos)) {
          pos += op.length();
          return new Token(TokenType.ASSIGN_OP, op, hadWs, hadNl, blankNl);
        }
      }
      for (final String op : THREE_CHAR_OPS) {
        if (src.startsWith(op, pos)) {
          pos += op.length();
          final TokenType type;
          if ("...".equals(op)) {
            type = TokenType.SPREAD;
          } else if (op.endsWith("=")) {
            type = TokenType.ASSIGN_OP;
          } else {
            type = TokenType.BINARY_OP;
          }
          return new Token(type, op, hadWs, hadNl, blankNl);
        }
      }

      // '?.' is optional chaining ONLY when not followed by an ASCII digit (e.g. a?.5:1)
      if (c == '?' && pos + 1 < len && src.charAt(pos + 1) == '.'
          && !(pos + 2 < len && isAsciiDigit(src.charAt(pos + 2)))) {
        pos += 2;
        return new Token(TokenType.OPTIONAL_CHAIN, "?.", hadWs, hadNl, blankNl);
      }

      for (final String op : TWO_CHAR_OPS) {
        if (src.startsWith(op, pos)) {
          pos += op.length();
          final TokenType type;
          if ("=>".equals(op)) {
            type = TokenType.ARROW;
          } else if ("++".equals(op) || "--".equals(op)) {
            type = TokenType.INC_DEC;
          } else if (op.endsWith("=") && !"==".equals(op) && !"!=".equals(op)
              && !"<=".equals(op) && !">=".equals(op)) {
            type = TokenType.ASSIGN_OP;
          } else {
            type = TokenType.BINARY_OP;
          }
          return new Token(type, op, hadWs, hadNl, blankNl);
        }
      }

      // Single-character punctuators
      pos++;
      final TokenType singleType;
      switch (c) {
        case '{':
          singleType = TokenType.LBRACE;
          break;
        case '}':
          singleType = TokenType.RBRACE;
          break;
        case '(':
          singleType = TokenType.LPAREN;
          break;
        case ')':
          singleType = TokenType.RPAREN;
          break;
        case '[':
          singleType = TokenType.LBRACKET;
          break;
        case ']':
          singleType = TokenType.RBRACKET;
          break;
        case ';':
          singleType = TokenType.SEMICOLON;
          break;
        case ',':
          singleType = TokenType.COMMA;
          break;
        case '.':
          singleType = TokenType.DOT;
          break;
        case ':':
          singleType = TokenType.COLON;
          break;
        case '?':
          singleType = TokenType.QUESTION;
          break;
        case '=':
          singleType = TokenType.ASSIGN_OP;
          break;
        case '+':
        case '-':
          singleType = TokenType.PLUS_MINUS;
          break;
        case '!':
        case '~':
          singleType = TokenType.UNARY_ONLY_OP;
          break;
        default:
          singleType = TokenType.BINARY_OP;
          break;
      }
      return new Token(singleType, String.valueOf(c), hadWs, hadNl, blankNl);
    }

    private void updateLexState(final Token tok) {
      final TokenType type = tok.type;
      final String text = tok.text;

      // Track class header until '{' at matching nesting depth
      if (type == TokenType.KEYWORD && "class".equals(text)) {
        expectingClassBody = true;
        classHeaderDepth = lexParenStack.size();
      }

      // Track ternary '?' and ':'
      boolean wasTernaryColon = false;
      if (type == TokenType.QUESTION) {
        ternaryDepth++;
      } else if (type == TokenType.COLON) {
        if (inCaseHeader && ternaryDepth == caseStartTernaryDepth) {
          inCaseHeader = false;
        } else if (ternaryDepth > 0) {
          ternaryDepth--;
          wasTernaryColon = true;
        }
      }

      if (type == TokenType.KEYWORD && ("case".equals(text) || "default".equals(text))
          && lexBraceStack.peek() == BraceKind.SWITCH) {
        inCaseHeader = true;
        caseStartTernaryDepth = ternaryDepth;
      }

      if (type == TokenType.LPAREN) {
        final ParenKind pk;
        if (prevNonCommentType == TokenType.KEYWORD) {
          if ("for".equals(prevNonCommentText)) {
            pk = ParenKind.FOR_HEADER;
          } else if ("switch".equals(prevNonCommentText)) {
            pk = ParenKind.SWITCH_COND;
          } else if (CONTROL_PAREN_KEYWORDS.contains(prevNonCommentText)) {
            pk = ParenKind.CONTROL_COND;
          } else {
            pk = ParenKind.NORMAL;
          }
        } else {
          pk = ParenKind.NORMAL;
        }
        lexParenStack.push(pk);
        lexParenTernaryStack.push(ternaryDepth);
        ternaryDepth = 0;
      } else if (type == TokenType.RPAREN) {
        lastClosedParenKind = lexParenStack.isEmpty() ? ParenKind.NORMAL : lexParenStack.pop();
        if (!lexParenTernaryStack.isEmpty()) {
          ternaryDepth = lexParenTernaryStack.pop();
        }
      } else if (type == TokenType.LBRACKET) {
        lexBracketTernaryStack.push(ternaryDepth);
        ternaryDepth = 0;
      } else if (type == TokenType.RBRACKET) {
        if (!lexBracketTernaryStack.isEmpty()) {
          ternaryDepth = lexBracketTernaryStack.pop();
        }
      } else if (type == TokenType.LBRACE) {
        final BraceKind kind = classifyOpeningBrace(tok.hadNewlineBefore);
        lexBraceStack.push(kind);
        lexBraceTernaryStack.push(ternaryDepth);
        ternaryDepth = 0;
        if (expectingClassBody && kind == BraceKind.BLOCK && lexParenStack.size() == classHeaderDepth) {
          expectingClassBody = false;
        }
      } else if (type == TokenType.RBRACE) {
        lastClosedBraceKind = lexBraceStack.isEmpty() ? BraceKind.BLOCK : lexBraceStack.pop();
        if (!lexBraceTernaryStack.isEmpty()) {
          ternaryDepth = lexBraceTernaryStack.pop();
        }
      } else if (type == TokenType.TEMPLATE_HEAD) {
        lexBraceTernaryStack.push(ternaryDepth);
        ternaryDepth = 0;
      } else if (type == TokenType.TEMPLATE_MIDDLE) {
        if (!lexBraceTernaryStack.isEmpty()) {
          // Keep saved outer ternaryDepth on stack and reset for the new interpolation
          ternaryDepth = 0;
        }
      } else if (type == TokenType.TEMPLATE_TAIL) {
        if (!lexBraceTernaryStack.isEmpty()) {
          ternaryDepth = lexBraceTernaryStack.pop();
        }
      }

      pendingBraceClassification = wasTernaryColon;
      prevNonCommentType = type;
      prevNonCommentText = text;
    }

    private BraceKind classifyOpeningBrace(final boolean hadNewlineBefore) {
      if (prevNonCommentType == TokenType.RPAREN && lastClosedParenKind == ParenKind.SWITCH_COND) {
        return BraceKind.SWITCH;
      }
      if (expectingClassBody && lexParenStack.size() == classHeaderDepth) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.RPAREN || prevNonCommentType == TokenType.ARROW) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.KEYWORD && BLOCK_PRECEDING_KEYWORDS.contains(prevNonCommentText)) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.NONE || prevNonCommentType == TokenType.SEMICOLON) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.LBRACE || prevNonCommentType == TokenType.TEMPLATE_HEAD
          || prevNonCommentType == TokenType.TEMPLATE_MIDDLE) {
        final BraceKind enclosing = lexBraceStack.peek();
        if (enclosing == BraceKind.BLOCK || enclosing == BraceKind.SWITCH) {
          return BraceKind.BLOCK;
        }
        return BraceKind.OBJECT;
      }
      if (prevNonCommentType == TokenType.RBRACE) {
        return (lastClosedBraceKind == BraceKind.BLOCK || lastClosedBraceKind == BraceKind.SWITCH)
            ? BraceKind.BLOCK : BraceKind.OBJECT;
      }
      if (prevNonCommentType == TokenType.COLON) {
        if (pendingBraceClassification) {
          return BraceKind.OBJECT;
        }
        final BraceKind enclosing = lexBraceStack.peek();
        return (enclosing == BraceKind.OBJECT) ? BraceKind.OBJECT : BraceKind.BLOCK;
      }
      if (hadNewlineBefore && isValueEndToken(prevNonCommentType, prevNonCommentText)) {
        // ASI before standalone block statement (e.g. `var a = 1\n{ ... }`)
        return BraceKind.BLOCK;
      }
      return BraceKind.OBJECT;
    }

    private boolean isRegexAllowed() {
      return isExprStartPosition(prevNonCommentType, prevNonCommentText, lastClosedParenKind, lastClosedBraceKind);
    }

    private String tryScanRegex() {
      final int start = pos;
      int p = pos + 1;
      boolean escaped = false;
      boolean inClass = false;
      while (p < len) {
        final char ch = src.charAt(p);
        if (isLineTerminator(ch)) {
          return null;
        }
        if (escaped) {
          escaped = false;
          p++;
          continue;
        }
        if (ch == '\\') {
          escaped = true;
          p++;
          continue;
        }
        if (ch == '[' && !inClass) {
          inClass = true;
          p++;
          continue;
        }
        if (ch == ']' && inClass) {
          inClass = false;
          p++;
          continue;
        }
        if (ch == '/' && !inClass) {
          p++;
          while (p < len && isRegexFlagChar(src.charAt(p))) {
            p++;
          }
          pos = p;
          return src.substring(start, pos);
        }
        p++;
      }
      return null;
    }

    private String scanQuotedString(final char quote) {
      final int start = pos;
      pos++;
      boolean escaped = false;
      while (pos < len) {
        final char ch = src.charAt(pos);
        if (escaped) {
          escaped = false;
          if (ch == '\r' && pos + 1 < len && src.charAt(pos + 1) == '\n') {
            pos += 2;
          } else {
            pos++;
          }
          continue;
        }
        if (ch == '\\') {
          escaped = true;
          pos++;
          continue;
        }
        if (ch == quote) {
          pos++;
          break;
        }
        pos++;
      }
      return src.substring(start, pos);
    }

    private Token scanTemplateLiteral(final boolean isStart, final boolean hadWs, final boolean hadNl,
        final boolean blankNl) {
      final int start = pos;
      pos++; // skip opening '`' or closing '}'
      boolean escaped = false;
      while (pos < len) {
        final char ch = src.charAt(pos);
        if (escaped) {
          escaped = false;
          pos++;
          continue;
        }
        if (ch == '\\') {
          escaped = true;
          pos++;
          continue;
        }
        if (ch == '`') {
          pos++;
          final TokenType type = isStart ? TokenType.TEMPLATE_COMPLETE : TokenType.TEMPLATE_TAIL;
          return new Token(type, src.substring(start, pos), hadWs, hadNl, blankNl);
        }
        if (ch == '$' && pos + 1 < len && src.charAt(pos + 1) == '{') {
          pos += 2;
          lexBraceStack.push(BraceKind.TEMPLATE_EXPR);
          final TokenType type = isStart ? TokenType.TEMPLATE_HEAD : TokenType.TEMPLATE_MIDDLE;
          return new Token(type, src.substring(start, pos), hadWs, hadNl, blankNl);
        }
        pos++;
      }
      final TokenType type = isStart ? TokenType.TEMPLATE_COMPLETE : TokenType.TEMPLATE_TAIL;
      return new Token(type, src.substring(start, pos), hadWs, hadNl, blankNl);
    }

    private String scanNumber() {
      final int start = pos;
      final char first = src.charAt(pos);
      if (first == '0' && pos + 1 < len) {
        final char next = src.charAt(pos + 1);
        if (next == 'x' || next == 'X' || next == 'b' || next == 'B' || next == 'o' || next == 'O') {
          pos += 2;
          while (pos < len && (isHexDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
            pos++;
          }
          if (pos < len && src.charAt(pos) == 'n') {
            pos++;
          }
          return src.substring(start, pos);
        }
      }

      if (first == '.') {
        pos++;
        while (pos < len && (isAsciiDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
          pos++;
        }
      } else {
        while (pos < len && (isAsciiDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
          pos++;
        }
        if (pos < len && src.charAt(pos) == '.' && !(pos + 1 < len && src.charAt(pos + 1) == '.')) {
          pos++;
          while (pos < len && (isAsciiDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
            pos++;
          }
        }
      }

      if (pos < len && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
        int expPos = pos + 1;
        if (expPos < len && (src.charAt(expPos) == '+' || src.charAt(expPos) == '-')) {
          expPos++;
        }
        if (expPos < len && isAsciiDigit(src.charAt(expPos))) {
          pos = expPos;
          while (pos < len && (isAsciiDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
            pos++;
          }
        }
      }

      if (pos < len && src.charAt(pos) == 'n') {
        pos++;
      }
      return src.substring(start, pos);
    }

    private void scanIdentifierBody() {
      while (pos < len) {
        final char ch = src.charAt(pos);
        if (ch == '\\' && pos + 1 < len && src.charAt(pos + 1) == 'u') {
          advanceUnicodeEscape();
        } else if (isIdentPart(ch, pos)) {
          pos++;
        } else {
          break;
        }
      }
    }

    private void advanceUnicodeEscape() {
      pos += 2; // skip unicode escape prefix
      if (pos < len && src.charAt(pos) == '{') {
        pos++;
        while (pos < len && src.charAt(pos) != '}') {
          pos++;
        }
        if (pos < len) {
          pos++; // skip '}'
        }
      } else {
        pos = Math.min(len, pos + 4);
      }
    }

    private boolean isIdentStart(final char c, final int index) {
      if (c == '$' || c == '_' || Character.isJavaIdentifierStart(c)) {
        return true;
      }
      return c == '\\' && index + 1 < len && src.charAt(index + 1) == 'u';
    }

    private boolean isIdentPart(final char c, final int index) {
      if (c == '$' || c == '_' || Character.isJavaIdentifierPart(c)) {
        return true;
      }
      return c == '\\' && index + 1 < len && src.charAt(index + 1) == 'u';
    }

    private static boolean isValueEndToken(final TokenType type, final String text) {
      switch (type) {
        case IDENTIFIER:
        case NUMBER:
        case STRING:
        case REGEX:
        case TEMPLATE_COMPLETE:
        case TEMPLATE_TAIL:
        case RPAREN:
        case RBRACKET:
        case INC_DEC:
          return true;
        case KEYWORD:
          return "this".equals(text) || "super".equals(text) || "break".equals(text)
              || "continue".equals(text) || "return".equals(text) || "debugger".equals(text)
              || "yield".equals(text);
        default:
          return false;
      }
    }
  }

  private static final class Formatter {
    private final List<Token> tokens;
    private final StringBuilder out;
    private final Deque<BraceFrame> braceStack = new ArrayDeque<>();
    private final Deque<ParenFrame> parenStack = new ArrayDeque<>();
    private final Deque<Integer> bracketTernaryStack = new ArrayDeque<>();
    private int indentLevel;

    private TokenType prevNonCommentType = TokenType.NONE;
    private String prevNonCommentText = "";
    private boolean prevNonCommentWasUnary;
    private boolean prevNonCommentWasPrefixIncDec;
    private BraceKind lastClosedBraceKind = BraceKind.BLOCK;
    private ParenKind lastClosedParenKind = ParenKind.NORMAL;
    private boolean expectingClassBody;
    private int classHeaderDepth = -1;
    private int ternaryDepth;
    private boolean prevColonWasTernary;
    private boolean inCaseHeader;
    private int caseStartTernaryDepth;

    private boolean atLineStart = true;
    private boolean pendingNewline;
    private boolean pendingBlankLine;
    private boolean prevTokenWasLineComment;
    private boolean prevBlockCommentHadNewline;
    private boolean justOpenedNonEmptyBrace;

    Formatter(final String source) {
      this.tokens = new Lexer(source).tokenize();
      this.out = new StringBuilder(source.length() + (source.length() >> 2));
    }

    String format() {
      for (int i = 0; i < tokens.size(); i++) {
        final Token tok = tokens.get(i);
        final Token nextNonComment = findNextNonComment(i + 1);

        if (tok.isComment()) {
          emitComment(tok);
          continue;
        }

        // Preserve any newline from input (or multiline block comment) unless already broken
        if (tok.hadNewlineBefore || prevBlockCommentHadNewline) {
          if (!atLineStart) {
            pendingNewline = true;
            if (tok.blankLineBefore && !justOpenedNonEmptyBrace && tok.type != TokenType.RBRACE) {
              pendingBlankLine = true;
            }
          }
          prevBlockCommentHadNewline = false;
        }

        if (tok.type == TokenType.RBRACE) {
          handleClosingBrace(tok, nextNonComment);
        } else {
          handleRegularToken(tok, nextNonComment, i);
        }
      }
      return out.toString();
    }

    private void emitComment(final Token tok) {
      final boolean trailingSameLine = !tok.hadNewlineBefore && pendingNewline
          && (prevNonCommentType == TokenType.SEMICOLON || prevNonCommentType == TokenType.COMMA
              || prevNonCommentType == TokenType.RBRACE);
      if (tok.hadNewlineBefore && !atLineStart) {
        pendingNewline = true;
        if (tok.blankLineBefore && !justOpenedNonEmptyBrace) {
          pendingBlankLine = true;
        }
      }
      if (pendingNewline && !trailingSameLine) {
        writeNewlineAndIndent(pendingBlankLine);
      } else if (!atLineStart && out.length() > 0) {
        final char last = out.charAt(out.length() - 1);
        if (last != ' ' && last != '\n') {
          out.append(' ');
        }
      }
      out.append(tok.text);
      atLineStart = false;
      justOpenedNonEmptyBrace = false;

      if (tok.type == TokenType.LINE_COMMENT) {
        pendingNewline = true;
        prevTokenWasLineComment = true;
      } else if (containsLineTerminator(tok.text)) {
        prevBlockCommentHadNewline = true;
      }
    }

    private void handleClosingBrace(final Token tok, final Token nextNonComment) {
      final BraceFrame frame = braceStack.isEmpty() ? null : braceStack.pop();
      final BraceKind closedKind = frame == null ? BraceKind.BLOCK : frame.kind;
      final boolean closedDoBlock = frame != null && frame.doBlock;
      lastClosedBraceKind = closedKind;

      if (frame != null) {
        ternaryDepth = frame.savedTernary;
      }

      if (closedKind != BraceKind.TEMPLATE_EXPR) {
        indentLevel = frame == null ? Math.max(0, indentLevel - 1) : frame.indentBefore;
        if (frame != null && !frame.empty && !atLineStart) {
          pendingNewline = true;
        }
      } else {
        // Template continuation '}' should stay attached to the template tail/middle
        pendingNewline = false;
        pendingBlankLine = false;
      }

      if (pendingNewline) {
        writeNewlineAndIndent(false);
      }
      out.append(tok.text);
      atLineStart = false;
      justOpenedNonEmptyBrace = false;
      prevTokenWasLineComment = false;
      prevBlockCommentHadNewline = false;

      updateContextAfterEmit(tok, false, false);

      if ((closedKind == BraceKind.BLOCK || closedKind == BraceKind.SWITCH)
          && shouldBreakAfterBlockClose(nextNonComment, closedDoBlock)) {
        pendingNewline = true;
      }
    }

    private void handleRegularToken(final Token tok, final Token nextNonComment, final int index) {
      final boolean isCaseOrDefault = tok.type == TokenType.KEYWORD
          && ("case".equals(tok.text) || "default".equals(tok.text))
          && !braceStack.isEmpty()
          && braceStack.peek().kind == BraceKind.SWITCH;

      // Dedent previous case body before printing the next case/default label
      if (isCaseOrDefault) {
        final BraceFrame sw = braceStack.peek();
        if (sw.inCaseBody) {
          sw.inCaseBody = false;
          indentLevel = Math.max(0, indentLevel - 1);
        }
        if (!atLineStart) {
          pendingNewline = true;
        }
      }

      final boolean currentIsUnary = (tok.type == TokenType.PLUS_MINUS || tok.type == TokenType.UNARY_ONLY_OP)
          && isUnaryPosition();

      final boolean isPrefixIncDec = tok.type == TokenType.INC_DEC
          && (isUnaryPosition() || tok.hadNewlineBefore || prevTokenWasLineComment);

      // Flush newline or emit separator space
      if (pendingNewline) {
        writeNewlineAndIndent(pendingBlankLine);
      } else if (!atLineStart && needsSpaceBefore(tok, currentIsUnary, isPrefixIncDec)) {
        out.append(' ');
      }

      // Compute LBRACE kind before mutating stacks
      BraceKind openedBraceKind = null;
      boolean emptyBracePair = false;
      boolean isDoBlock = false;
      if (tok.type == TokenType.LBRACE) {
        openedBraceKind = classifyOpeningBrace(tok.hadNewlineBefore);
        final Token nextRaw = (index + 1 < tokens.size()) ? tokens.get(index + 1) : null;
        emptyBracePair = nextRaw != null && nextRaw.type == TokenType.RBRACE;
        isDoBlock = openedBraceKind == BraceKind.BLOCK
            && prevNonCommentType == TokenType.KEYWORD
            && "do".equals(prevNonCommentText);
      }

      out.append(tok.text);
      atLineStart = false;
      prevTokenWasLineComment = false;
      prevBlockCommentHadNewline = false;
      justOpenedNonEmptyBrace = false;

      if (tok.type == TokenType.TEMPLATE_MIDDLE || tok.type == TokenType.TEMPLATE_TAIL) {
        if (!braceStack.isEmpty() && braceStack.peek().kind == BraceKind.TEMPLATE_EXPR) {
          ternaryDepth = braceStack.pop().savedTernary;
        }
      }

      if (tok.type == TokenType.LBRACE) {
        final int savedIndent = indentLevel;
        final int depth = parenStack.size() + bracketTernaryStack.size();
        braceStack.push(new BraceFrame(openedBraceKind, savedIndent, depth, emptyBracePair, isDoBlock, ternaryDepth));
        ternaryDepth = 0;
        if (!emptyBracePair) {
          indentLevel++;
          pendingNewline = true;
          justOpenedNonEmptyBrace = true;
        }
      } else if (tok.type == TokenType.TEMPLATE_HEAD || tok.type == TokenType.TEMPLATE_MIDDLE) {
        final int depth = parenStack.size() + bracketTernaryStack.size();
        braceStack.push(new BraceFrame(BraceKind.TEMPLATE_EXPR, indentLevel, depth, false, false, ternaryDepth));
        ternaryDepth = 0;
      }

      final boolean closedCaseColon = updateContextAfterEmit(tok, currentIsUnary, isPrefixIncDec);

      // Post-token ASI-safe automatic line breaks
      if (tok.type == TokenType.SEMICOLON) {
        if (parenStack.isEmpty() || parenStack.peek().kind != ParenKind.FOR_HEADER) {
          pendingNewline = true;
        }
      } else if (tok.type == TokenType.COMMA) {
        final BraceFrame top = braceStack.peek();
        if (top != null && top.kind == BraceKind.OBJECT
            && top.parenBracketDepthAtOpen == parenStack.size() + bracketTernaryStack.size()
            && !isInsideForHeader()
            && !(nextNonComment != null && nextNonComment.type == TokenType.RBRACE)) {
          pendingNewline = true;
        }
      } else if (closedCaseColon) {
        if (!braceStack.isEmpty() && braceStack.peek().kind == BraceKind.SWITCH) {
          braceStack.peek().inCaseBody = true;
          indentLevel++;
        }
        pendingNewline = true;
      }
    }

    private boolean updateContextAfterEmit(final Token tok, final boolean currentIsUnary,
        final boolean isPrefixIncDec) {
      final TokenType type = tok.type;
      final String text = tok.text;

      if (type == TokenType.KEYWORD && "class".equals(text)) {
        expectingClassBody = true;
        classHeaderDepth = parenStack.size();
      }

      boolean closedCaseColon = false;
      prevColonWasTernary = false;
      if (type == TokenType.QUESTION) {
        ternaryDepth++;
      } else if (type == TokenType.COLON) {
        if (inCaseHeader && ternaryDepth == caseStartTernaryDepth) {
          inCaseHeader = false;
          closedCaseColon = true;
        } else if (ternaryDepth > 0) {
          ternaryDepth--;
          prevColonWasTernary = true;
        }
      }

      if (type == TokenType.KEYWORD && ("case".equals(text) || "default".equals(text))
          && !braceStack.isEmpty() && braceStack.peek().kind == BraceKind.SWITCH) {
        inCaseHeader = true;
        caseStartTernaryDepth = ternaryDepth;
      }

      if (type == TokenType.LPAREN) {
        final ParenKind pk;
        if (prevNonCommentType == TokenType.KEYWORD) {
          if ("for".equals(prevNonCommentText)) {
            pk = ParenKind.FOR_HEADER;
          } else if ("switch".equals(prevNonCommentText)) {
            pk = ParenKind.SWITCH_COND;
          } else if (CONTROL_PAREN_KEYWORDS.contains(prevNonCommentText)) {
            pk = ParenKind.CONTROL_COND;
          } else {
            pk = ParenKind.NORMAL;
          }
        } else {
          pk = ParenKind.NORMAL;
        }
        parenStack.push(new ParenFrame(pk, ternaryDepth));
        ternaryDepth = 0;
      } else if (type == TokenType.RPAREN) {
        final ParenFrame pf = parenStack.isEmpty() ? null : parenStack.pop();
        lastClosedParenKind = pf == null ? ParenKind.NORMAL : pf.kind;
        if (pf != null) {
          ternaryDepth = pf.savedTernary;
        }
      } else if (type == TokenType.LBRACKET) {
        bracketTernaryStack.push(ternaryDepth);
        ternaryDepth = 0;
      } else if (type == TokenType.RBRACKET) {
        if (!bracketTernaryStack.isEmpty()) {
          ternaryDepth = bracketTernaryStack.pop();
        }
      } else if (type == TokenType.LBRACE && expectingClassBody && parenStack.size() == classHeaderDepth) {
        final BraceFrame top = braceStack.peek();
        if (top != null && top.kind == BraceKind.BLOCK) {
          expectingClassBody = false;
        }
      }

      prevNonCommentType = type;
      prevNonCommentText = text;
      prevNonCommentWasUnary = currentIsUnary;
      prevNonCommentWasPrefixIncDec = (type == TokenType.INC_DEC) && isPrefixIncDec;
      return closedCaseColon;
    }

    private BraceKind classifyOpeningBrace(final boolean hadNewlineBefore) {
      if (prevNonCommentType == TokenType.RPAREN && lastClosedParenKind == ParenKind.SWITCH_COND) {
        return BraceKind.SWITCH;
      }
      if (expectingClassBody && parenStack.size() == classHeaderDepth) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.RPAREN || prevNonCommentType == TokenType.ARROW) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.KEYWORD && BLOCK_PRECEDING_KEYWORDS.contains(prevNonCommentText)) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.NONE || prevNonCommentType == TokenType.SEMICOLON) {
        return BraceKind.BLOCK;
      }
      if (prevNonCommentType == TokenType.LBRACE || prevNonCommentType == TokenType.TEMPLATE_HEAD
          || prevNonCommentType == TokenType.TEMPLATE_MIDDLE) {
        final BraceFrame enclosing = braceStack.peek();
        final BraceKind ek = enclosing == null ? null : enclosing.kind;
        if (ek == BraceKind.BLOCK || ek == BraceKind.SWITCH) {
          return BraceKind.BLOCK;
        }
        return BraceKind.OBJECT;
      }
      if (prevNonCommentType == TokenType.RBRACE) {
        return (lastClosedBraceKind == BraceKind.BLOCK || lastClosedBraceKind == BraceKind.SWITCH)
            ? BraceKind.BLOCK : BraceKind.OBJECT;
      }
      if (prevNonCommentType == TokenType.COLON) {
        if (prevColonWasTernary) {
          return BraceKind.OBJECT;
        }
        final BraceFrame enclosing = braceStack.peek();
        return (enclosing != null && enclosing.kind == BraceKind.OBJECT) ? BraceKind.OBJECT : BraceKind.BLOCK;
      }
      if (hadNewlineBefore && Lexer.isValueEndToken(prevNonCommentType, prevNonCommentText)) {
        return BraceKind.BLOCK;
      }
      return BraceKind.OBJECT;
    }

    private boolean shouldBreakAfterBlockClose(final Token next, final boolean closedDoBlock) {
      if (next == null) {
        return false;
      }
      if (!parenStack.isEmpty() || !bracketTernaryStack.isEmpty()) {
        return false;
      }
      switch (next.type) {
        case SEMICOLON:
        case COMMA:
        case RPAREN:
        case RBRACKET:
        case RBRACE:
        case DOT:
        case OPTIONAL_CHAIN:
        case LPAREN:
        case LBRACKET:
        case QUESTION:
        case COLON:
        case ARROW:
        case ASSIGN_OP:
        case BINARY_OP:
        case PLUS_MINUS:
        case TEMPLATE_COMPLETE:
        case TEMPLATE_HEAD:
          return false;
        case KEYWORD:
          if ("while".equals(next.text)) {
            return !closedDoBlock;
          }
          return !BLOCK_CONTINUATION_KEYWORDS.contains(next.text);
        default:
          return true;
      }
    }

    private boolean needsSpaceBefore(final Token tok, final boolean currentIsUnary, final boolean isPrefixIncDec) {
      final TokenType curr = tok.type;
      final TokenType prev = prevNonCommentType;

      if (prev == TokenType.NONE || prev == TokenType.LPAREN || prev == TokenType.LBRACKET
          || prev == TokenType.TEMPLATE_HEAD || prev == TokenType.TEMPLATE_MIDDLE) {
        return false;
      }
      if (prev == TokenType.LBRACE && !braceStack.isEmpty() && braceStack.peek().kind == BraceKind.TEMPLATE_EXPR) {
        return false;
      }
      if (curr == TokenType.TEMPLATE_TAIL || curr == TokenType.TEMPLATE_MIDDLE) {
        return false;
      }

      // Never merge adjacent tokens into a different token
      if (mustSeparateTokens(tok)) {
        return true;
      }

      // No space before punctuation terminators/separators
      if (curr == TokenType.SEMICOLON || curr == TokenType.COMMA
          || curr == TokenType.RPAREN || curr == TokenType.RBRACKET
          || curr == TokenType.OPTIONAL_CHAIN) {
        return false;
      }
      if (curr == TokenType.DOT) {
        return false;
      }
      if (prev == TokenType.DOT || prev == TokenType.OPTIONAL_CHAIN || prev == TokenType.SPREAD) {
        return false;
      }

      // Keep unary prefix operators attached to their operand
      if (prevNonCommentWasUnary || prev == TokenType.UNARY_ONLY_OP) {
        return false;
      }
      if (prev == TokenType.INC_DEC && prevNonCommentWasPrefixIncDec) {
        // Prefix ++/-- stays attached to operand
        return false;
      }

      // Postfix ++/-- stays attached to operand
      if (curr == TokenType.INC_DEC && !isPrefixIncDec) {
        return false;
      }

      // Keyword spacing
      if (prev == TokenType.KEYWORD) {
        if ("function".equals(prevNonCommentText) && curr == TokenType.BINARY_OP && "*".equals(tok.text)) {
          return false;
        }
        if ("yield".equals(prevNonCommentText) && curr == TokenType.BINARY_OP && "*".equals(tok.text)) {
          return false;
        }
        if (curr == TokenType.LPAREN) {
          return SPACE_BEFORE_LPAREN_KEYWORDS.contains(prevNonCommentText);
        }
        if (curr == TokenType.LBRACE) {
          return true;
        }
        if (curr == TokenType.COLON) {
          return false; // default:
        }
        if (curr == TokenType.LBRACKET) {
          return KEYWORD_PREFIX_OPS.contains(prevNonCommentText) || KEYWORD_BINARY_OPS.contains(prevNonCommentText)
              || "else".equals(prevNonCommentText) || "case".equals(prevNonCommentText);
        }
        return true;
      }

      // Space after ':', ',', ';', '?', '=>', binary/assignment operators
      if (prev == TokenType.COLON || prev == TokenType.COMMA || prev == TokenType.SEMICOLON
          || prev == TokenType.QUESTION || prev == TokenType.ARROW || prev == TokenType.ASSIGN_OP) {
        return true;
      }
      if (prev == TokenType.BINARY_OP || (prev == TokenType.PLUS_MINUS && !prevNonCommentWasUnary)) {
        return true;
      }

      // Space before binary/assignment/ternary/'=>'/'{'
      if (curr == TokenType.ARROW || curr == TokenType.ASSIGN_OP || curr == TokenType.QUESTION) {
        return true;
      }
      if (curr == TokenType.BINARY_OP || (curr == TokenType.PLUS_MINUS && !currentIsUnary)) {
        return true;
      }
      if (curr == TokenType.COLON) {
        return ternaryDepth > 0 && !(inCaseHeader && ternaryDepth == caseStartTernaryDepth);
      }
      if (curr == TokenType.LBRACE) {
        return true;
      }
      if (curr == TokenType.KEYWORD) {
        if (KEYWORD_BINARY_OPS.contains(tok.text) || BLOCK_CONTINUATION_KEYWORDS.contains(tok.text)
            || "while".equals(tok.text)) {
          return true;
        }
      }

      // Unary operator preceded by value/keyword/etc. (e.g. `return -x`, `a + -b`)
      if (currentIsUnary || isPrefixIncDec) {
        return false;
      }

      // Identifier followed by identifier/number/template (e.g. `async foo`, `of [1]`)
      if ((prev == TokenType.IDENTIFIER || prev == TokenType.RPAREN)
          && (curr == TokenType.IDENTIFIER || curr == TokenType.KEYWORD || curr == TokenType.NUMBER)) {
        return true;
      }

      return false;
    }

    private boolean mustSeparateTokens(final Token tok) {
      if (out.length() == 0) {
        return false;
      }
      final char prevChar = out.charAt(out.length() - 1);
      final char nextChar = tok.text.charAt(0);

      // Avoid merging `1 .toString()` into `1.toString()`
      if (prevNonCommentType == TokenType.NUMBER && tok.type == TokenType.DOT && tok.hadWhitespaceBefore) {
        return true;
      }
      // Word/number/keyword + word/number/keyword
      if (isWordChar(prevChar) && isWordChar(nextChar)) {
        return true;
      }
      // '+'/'++' + '+'/'++' or '-'/'--' + '-'/'--'
      if (prevChar == '+' && nextChar == '+') {
        return true;
      }
      if (prevChar == '-' && nextChar == '-') {
        return true;
      }
      // '/' + '/' or '*' could form a comment
      if (prevChar == '/' && (nextChar == '/' || nextChar == '*')) {
        return true;
      }
      // 'a?.5' must not merge '?' and '.5' if there was space (though '?.' check in lexer handles it)
      if (prevChar == '?' && tok.type == TokenType.NUMBER && nextChar == '.') {
        return true;
      }
      // Avoid merging '<' and '!' into an HTML open comment '<!--'
      if (prevChar == '<' && nextChar == '!') {
        return true;
      }
      // Avoid merging '--' and '>' into an HTML close comment '-->'
      if (prevNonCommentType == TokenType.INC_DEC && "--".equals(prevNonCommentText) && nextChar == '>') {
        return true;
      }
      return false;
    }

    private boolean isUnaryPosition() {
      return isExprStartPosition(prevNonCommentType, prevNonCommentText, lastClosedParenKind, lastClosedBraceKind);
    }

    private boolean isInsideForHeader() {
      for (final ParenFrame pf : parenStack) {
        if (pf.kind == ParenKind.FOR_HEADER) {
          return true;
        }
      }
      return false;
    }

    private Token findNextNonComment(final int startIdx) {
      for (int i = startIdx; i < tokens.size(); i++) {
        final Token t = tokens.get(i);
        if (!t.isComment()) {
          return t;
        }
      }
      return null;
    }

    private void writeNewlineAndIndent(final boolean withBlankLine) {
      if (withBlankLine) {
        out.append('\n');
      }
      out.append('\n');
      for (int i = 0; i < indentLevel; i++) {
        out.append(INDENT_UNIT);
      }
      atLineStart = false;
      pendingNewline = false;
      pendingBlankLine = false;
    }
  }

  private static boolean isExprStartPosition(final TokenType prevType, final String prevText,
      final ParenKind lastClosedParen, final BraceKind lastClosedBrace) {
    switch (prevType) {
      case NONE:
      case LPAREN:
      case LBRACKET:
      case LBRACE:
      case TEMPLATE_HEAD:
      case TEMPLATE_MIDDLE:
      case SEMICOLON:
      case COMMA:
      case COLON:
      case QUESTION:
      case ARROW:
      case SPREAD:
      case UNARY_ONLY_OP:
      case PLUS_MINUS:
      case ASSIGN_OP:
      case BINARY_OP:
        return true;
      case INC_DEC:
        return false;
      case RPAREN:
        return lastClosedParen == ParenKind.CONTROL_COND || lastClosedParen == ParenKind.FOR_HEADER;
      case RBRACE:
        return lastClosedBrace == BraceKind.BLOCK || lastClosedBrace == BraceKind.SWITCH;
      case KEYWORD:
        return EXPR_INTRODUCING_KEYWORDS.contains(prevText);
      default:
        return false;
    }
  }

  private static boolean isWhitespace(final char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f'
        || c == '\u000B' || c == '\u00A0' || c == '\uFEFF'
        || c == '\u2028' || c == '\u2029' || Character.isWhitespace(c);
  }

  private static boolean isLineTerminator(final char c) {
    return c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029';
  }

  private static boolean containsLineTerminator(final String s) {
    for (int i = 0; i < s.length(); i++) {
      if (isLineTerminator(s.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  private static boolean isAsciiDigit(final char c) {
    return c >= '0' && c <= '9';
  }

  private static boolean isHexDigit(final char c) {
    return isAsciiDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
  }

  private static boolean isRegexFlagChar(final char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }

  private static boolean isWordChar(final char c) {
    return c == '$' || c == '_' || Character.isJavaIdentifierPart(c);
  }
}
