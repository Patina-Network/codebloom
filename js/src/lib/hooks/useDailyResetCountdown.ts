import { useEffect, useState } from "react";

const getNextReset = (now: number) => new Date(now).setUTCHours(24, 0, 0, 0);

/**
 * Counts down to the next LeetCode daily challenge, which is released at midnight UTC.
 *
 * The time left is derived from the clock on every tick instead of being decremented, so it stays
 * correct in throttled background tabs and rolls over to the next day by itself.
 *
 * Returns the seconds left and the `Date` of the next reset.
 */
export function useDailyResetCountdown() {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const intervalId = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(intervalId);
  }, []);

  const nextReset = getNextReset(now);

  return {
    secondsLeft: Math.ceil((nextReset - now) / 1000),
    resetsAt: new Date(nextReset),
  };
}
