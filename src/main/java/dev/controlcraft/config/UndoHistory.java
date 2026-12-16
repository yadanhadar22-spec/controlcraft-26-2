package dev.controlcraft.config;

import java.util.ArrayDeque;
import java.util.Deque;

public class UndoHistory<T> {
    private final int maxStates;
    private final Deque<T> undoStack = new ArrayDeque<>();
    private final Deque<T> redoStack = new ArrayDeque<>();

    public UndoHistory(int maxStates) {
        this.maxStates = Math.max(5, maxStates);
    }

    public void pushSnapshot(T snapshot) {
        if (snapshot == null) return;
        undoStack.push(snapshot);
        while (undoStack.size() > maxStates) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public T undo(T currentState) {
        if (undoStack.isEmpty()) return null;
        if (currentState != null) redoStack.push(currentState);
        return undoStack.pop();
    }

    public T redo(T currentState) {
        if (redoStack.isEmpty()) return null;
        if (currentState != null) undoStack.push(currentState);
        return redoStack.pop();
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }
}
