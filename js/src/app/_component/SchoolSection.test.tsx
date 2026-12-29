import {
  authHandler,
  authUnauthenticatedHandler,
  authWithSchoolHandler,
} from "@/__mock__/settings";
import SchoolSection from "@/app/_component/SchoolSection";
import { TestUtils } from "@/lib/test";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { setupServer } from "msw/node";

describe("SchoolSection", () => {
  const server = setupServer();

  beforeAll(() => server.listen());
  afterEach(() => server.resetHandlers());
  afterAll(() => server.close());

  it.each([
    {
      user: "a signed out user",
      handler: authUnauthenticatedHandler,
      label: "Sign up with Discord",
      href: "/api/auth/flow/discord",
    },
    {
      user: "a user without a verified school",
      handler: authHandler,
      label: "Verify your school email",
      href: "/settings",
    },
    {
      user: "a user with a verified school",
      handler: authWithSchoolHandler,
      label: "View leaderboard",
      href: "/leaderboard",
    },
  ])("links $user to $href", async ({ handler, label, href }) => {
    server.use(handler);
    TestUtils.getRenderWithAllProvidersFn()(<SchoolSection />);

    expect(await screen.findByRole("link", { name: label })).toHaveAttribute(
      "href",
      href,
    );
  });

  it("shows the remaining schools after clicking Show All", async () => {
    server.use(authUnauthenticatedHandler);
    TestUtils.getRenderWithAllProvidersFn()(<SchoolSection />);
    const hiddenSchool = "Borough of Manhattan Community College";
    expect(screen.queryByText(hiddenSchool)).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "Show All" }));
    expect(screen.getByText(hiddenSchool)).toBeInTheDocument();

    await userEvent.click(screen.getByRole("button", { name: "Show Less" }));
    expect(screen.queryByText(hiddenSchool)).not.toBeInTheDocument();
  });
});
