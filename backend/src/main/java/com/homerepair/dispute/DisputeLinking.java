package com.homerepair.dispute;

/**
 * Marks booking and payment dispute changes made by the dispute case workflow itself, so the
 * listener that links changes from the older booking and finance screens does not react to them.
 */
final class DisputeLinking {

  private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

  private DisputeLinking() {}

  static void run(Runnable action) {
    DEPTH.set(DEPTH.get() + 1);
    try {
      action.run();
    } finally {
      int depth = DEPTH.get() - 1;
      if (depth == 0) DEPTH.remove();
      else DEPTH.set(depth);
    }
  }

  static boolean active() {
    return DEPTH.get() > 0;
  }
}
