import DailyResetCountdown from "@/app/_component/DailyResetCountdown";
import { TestUtils } from "@/lib/test";
import { act, screen } from "@testing-library/react";

describe("DailyResetCountdown", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-12-22T18:54:57Z"));
    TestUtils.getRenderWithAllProvidersFn()(<DailyResetCountdown />);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("should show the padded time left until midnight UTC", () => {
    expect(screen.getByRole("timer")).toHaveTextContent("05hrs05min03sec");
  });

  it("should tick every second", () => {
    act(() => vi.advanceTimersByTime(1000));

    expect(screen.getByRole("timer")).toHaveTextContent("05hrs05min02sec");
  });

  it("should show the reset time in the user's time zone", () => {
    const localResetTime = new Date("2026-12-23T00:00:00Z").toLocaleTimeString(
      "en-US",
      { hour: "numeric", minute: "2-digit", timeZoneName: "short" },
    );

    expect(
      screen.getByText(`Resets daily at ${localResetTime}`),
    ).toBeInTheDocument();
  });
});
