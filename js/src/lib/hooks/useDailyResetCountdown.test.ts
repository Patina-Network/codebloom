import { useDailyResetCountdown } from "@/lib/hooks/useDailyResetCountdown";
import { act, renderHook } from "@testing-library/react";

describe("useDailyResetCountdown", () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it.each([
    ["winter (7 PM EST)", "2026-12-22T18:00:00-05:00"],
    ["summer (8 PM EDT)", "2026-07-22T19:00:00-04:00"],
  ])("counts down to midnight UTC in %s", (_, now) => {
    vi.setSystemTime(new Date(now));

    const { result } = renderHook(() => useDailyResetCountdown());

    expect(result.current.secondsLeft).toBe(60 * 60);
  });

  it("rolls over to the next day after a reset", () => {
    vi.setSystemTime(new Date("2026-12-22T23:59:59Z"));

    const { result } = renderHook(() => useDailyResetCountdown());
    expect(result.current.secondsLeft).toBe(1);

    act(() => vi.advanceTimersByTime(1000));

    expect(result.current.secondsLeft).toBe(24 * 60 * 60);
    expect(result.current.resetsAt).toEqual(new Date("2026-12-24T00:00:00Z"));
  });
});
