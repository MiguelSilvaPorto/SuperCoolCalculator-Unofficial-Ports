/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Amount typing, expression evaluation and mouse wheel steps adapted from Super Cool Calculator
 * 1.7.3 by XxRonaldxX (MIT), file client/screen/AmountMath.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.order.client;

/** Amount field arithmetic and wheel steps of the original order window. */
public final class OrderAmount {

    public static final long INVALID = Long.MIN_VALUE;
    public static final int MAX_LENGTH = 24;

    private OrderAmount() {}

    public static boolean allowed(char c) {
        return c >= '0' && c <= '9' || c == '+'
            || c == '-'
            || c == '*'
            || c == '/'
            || c == 'x'
            || c == 'X'
            || c == '('
            || c == ')'
            || c == ' '
            || c == '.'
            || c == ','
            || "kKmMgG".indexOf(c) >= 0;
    }

    public static boolean isExpression(String text) {
        if (text == null) {
            return false;
        }
        String trimmed = text.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') {
                return true;
            }
        }
        return false;
    }

    public static long eval(String text) {
        if (text == null) {
            return INVALID;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return INVALID;
        }
        try {
            Parser parser = new Parser(trimmed);
            double value = parser.expr();
            parser.skip();
            if (parser.pos != parser.text.length()) {
                return INVALID;
            }
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return INVALID;
            }
            if (value >= 9.0E15) {
                return 9000000000000000L;
            }
            if (value <= -9.0E15) {
                return -9000000000000000L;
            }
            return Math.round(value);
        } catch (RuntimeException e) {
            return INVALID;
        }
    }

    public static long clamped(String text, long min, long max, long fallback) {
        long value = eval(text);
        if (value == INVALID) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    /** Scroll step: Ctrl steps 64, Shift 16, otherwise 1. */
    public static long wheelStep(boolean shift, boolean ctrl) {
        if (ctrl) {
            return 64L;
        }
        if (shift) {
            return 16L;
        }
        return 1L;
    }

    public static long wheel(long current, double scroll, long step, long min, long max) {
        if (scroll == 0.0D) {
            return Math.max(min, Math.min(max, current));
        }
        long next = current + (scroll > 0.0D ? step : -step);
        return Math.max(min, Math.min(max, next));
    }

    private static boolean isNumberChar(char c) {
        return c >= '0' && c <= '9' || c == '.' || c == ',';
    }

    private static final class Parser {

        final String text;
        int pos;

        Parser(String text) {
            this.text = text;
        }

        void skip() {
            while (this.pos < this.text.length() && this.text.charAt(this.pos) == ' ') {
                this.pos++;
            }
        }

        double expr() {
            double value = term();
            while (true) {
                skip();
                if (pos >= text.length()) {
                    return value;
                }
                char c = text.charAt(pos);
                if (c == '+') {
                    pos++;
                    value += term();
                } else if (c == '-') {
                    pos++;
                    value -= term();
                } else {
                    return value;
                }
            }
        }

        double term() {
            double value = factor();
            while (true) {
                skip();
                if (pos >= text.length()) {
                    return value;
                }
                char c = text.charAt(pos);
                if (c == '*' || c == 'x' || c == 'X') {
                    pos++;
                    value *= factor();
                } else if (c == '/') {
                    pos++;
                    double divisor = factor();
                    if (divisor == 0.0D) {
                        throw new ArithmeticException("division by zero");
                    }
                    value /= divisor;
                } else {
                    return value;
                }
            }
        }

        double factor() {
            skip();
            if (pos >= text.length()) {
                throw new IllegalStateException("end");
            }
            char c = text.charAt(pos);
            if (c == '+') {
                pos++;
                return factor();
            }
            if (c == '-') {
                pos++;
                return -factor();
            }
            if (c == '(') {
                pos++;
                double value = expr();
                skip();
                if (pos < text.length() && text.charAt(pos) == ')') {
                    pos++;
                    return value;
                }
                throw new IllegalStateException(")");
            }
            int start = pos;
            while (pos < text.length() && isNumberChar(text.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalStateException("number");
            }
            String number = text.substring(start, pos);
            double multiplier = 1.0D;
            if (pos < text.length()) {
                char suffix = Character.toLowerCase(text.charAt(pos));
                if (suffix == 'k') {
                    multiplier = 1000.0D;
                } else if (suffix == 'm') {
                    multiplier = 1000000.0D;
                } else if (suffix == 'g') {
                    multiplier = 1000000000.0D;
                }
                if (multiplier > 1.0D) {
                    pos++;
                }
            }
            if (multiplier == 1.0D && number.matches("[0-9]{1,3}([.,][0-9]{3})+")) {
                number = number.replace(".", "")
                    .replace(",", "");
            } else {
                number = number.replace(',', '.');
            }
            if (!number.matches("[0-9]+([.][0-9]+)?|[.][0-9]+")) {
                throw new IllegalStateException("number");
            }
            if (number.length() > 16) {
                throw new IllegalStateException("long");
            }
            return Double.parseDouble(number) * multiplier;
        }
    }
}
