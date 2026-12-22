import OurFeatures from "@/app/_component/OurFeatures";
import { TestUtils } from "@/lib/test";
import { screen } from "@testing-library/react";

describe("OurFeatures", () => {
  beforeEach(() => {
    TestUtils.getRenderWithAllProvidersFn()(<OurFeatures />);
  });

  it("links to the leaderboard page", () => {
    expect(
      screen.getByRole("link", { name: "View leaderboard" }),
    ).toHaveAttribute("href", "/leaderboard");
  });

  it("shows the CodeBloom logo in the submission points card", () => {
    expect(screen.getByAltText("CodeBloom logo")).toBeInTheDocument();
  });

  it("shows a countdown to the next daily challenge", () => {
    expect(screen.getByRole("timer")).toBeInTheDocument();
  });
});
