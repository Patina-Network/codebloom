import { successfulLeaderboardHandlers } from "@/__mock__/leaderboard";
import { authUnauthenticatedHandler } from "@/__mock__/settings";
import AboutUs from "@/app/_component/AboutUs";
import { TestUtils } from "@/lib/test";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { setupServer } from "msw/node";

describe("AboutUs", () => {
  const server = setupServer(
    ...successfulLeaderboardHandlers,
    authUnauthenticatedHandler,
  );

  beforeAll(() => server.listen());
  afterEach(() => server.resetHandlers());
  afterAll(() => server.close());

  beforeEach(() => {
    TestUtils.getRenderWithAllProvidersFn()(<AboutUs />);
  });

  it("shows the features before the supported schools", () => {
    const features = screen.getByText("Explore Our Features");
    const schools = screen.getByText("Supported Universities & Colleges");

    expect(
      features.compareDocumentPosition(schools) &
        Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });

  it("scrolls to the features when clicking Learn More", async () => {
    const scrollIntoView = vi.fn();
    Element.prototype.scrollIntoView = scrollIntoView;

    await userEvent.click(
      screen.getAllByRole("button", { name: "Learn More" })[0],
    );

    expect(scrollIntoView).toHaveBeenCalledOnce();
    expect(scrollIntoView.mock.contexts[0]).toContainElement(
      screen.getByText("Explore Our Features"),
    );
  });
});
