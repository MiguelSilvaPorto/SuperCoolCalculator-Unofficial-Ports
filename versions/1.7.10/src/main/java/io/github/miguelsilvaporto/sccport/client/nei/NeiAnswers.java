package io.github.miguelsilvaporto.sccport.client.nei;

import java.lang.reflect.Method;
import java.util.ArrayList;

/** What our links give NEI for a question they do not know: never nothing where NEI goes on counting with it. */
public final class NeiAnswers {

    private NeiAnswers() {}

    public static Object unknown(Method question) {
        Class<?> type = question.getReturnType();
        if (type == boolean.class) {
            return Boolean.FALSE;
        }
        if (type == int.class) {
            return Integer.valueOf(0);
        }
        if (type.isAssignableFrom(ArrayList.class) && type != Object.class) {
            return new ArrayList<Object>();
        }
        return null;
    }
}
