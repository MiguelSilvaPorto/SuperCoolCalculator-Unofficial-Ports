package io.github.miguelsilvaporto.sccport.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Chooses the one leading Calculator Controller of a network. The original sorts controllers by
 * dimension id and block position and lets only the first one bill and run standing orders
 * ({@code NetworkView.sortControllers}, {@code CalculatorControllerBlockEntity.bill}); the
 * others rest (report #130 confirms two controllers can end up in one network).
 */
public final class ControllerElection {

    /** Where a controller is: dimension id and packed block position. */
    public static final class Node {

        private final String dimension;
        private final long position;
        private final String label;

        public Node(String dimension, long position, String label) {
            this.dimension = dimension == null ? "" : dimension;
            this.position = position;
            this.label = label == null ? "" : label;
        }

        public String dimension() {
            return dimension;
        }

        public long position() {
            return position;
        }

        public String label() {
            return label;
        }

        @Override
        public String toString() {
            return label.isEmpty() ? dimension + "@" + position : label;
        }
    }

    public static final class Result {

        private final Node leader;
        private final List<Node> resting;
        private final List<Node> ordered;

        private Result(Node leader, List<Node> resting, List<Node> ordered) {
            this.leader = leader;
            this.resting = Collections.unmodifiableList(resting);
            this.ordered = Collections.unmodifiableList(ordered);
        }

        public boolean hasLeader() {
            return leader != null;
        }

        public Node leader() {
            return leader;
        }

        /** Controllers that count nothing and rest, in the deterministic order. */
        public List<Node> resting() {
            return resting;
        }

        public List<Node> ordered() {
            return ordered;
        }
    }

    private static final Comparator<Node> ORDER = new Comparator<Node>() {

        @Override
        public int compare(Node left, Node right) {
            int byDimension = left.dimension.compareTo(right.dimension);
            if (byDimension != 0) {
                return byDimension;
            }
            return Long.compare(left.position, right.position);
        }
    };

    private ControllerElection() {}

    public static Result elect(List<Node> controllers) {
        List<Node> sorted = new ArrayList<Node>();
        if (controllers != null) {
            for (Node node : controllers) {
                if (node != null) {
                    sorted.add(node);
                }
            }
        }
        Collections.sort(sorted, ORDER);
        if (sorted.isEmpty()) {
            return new Result(null, new ArrayList<Node>(), sorted);
        }
        Node leader = sorted.get(0);
        List<Node> resting = new ArrayList<Node>();
        for (int i = 1; i < sorted.size(); i++) {
            resting.add(sorted.get(i));
        }
        return new Result(leader, resting, sorted);
    }

    public static Node leader(List<Node> controllers) {
        return elect(controllers).leader();
    }

    public static boolean isLeader(Node node, List<Node> controllers) {
        return node != null && node.equals(leader(controllers));
    }
}
