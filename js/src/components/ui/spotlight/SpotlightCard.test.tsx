import SpotlightCard from "@/components/ui/spotlight/SpotlightCard";
import SpotlightContainer from "@/components/ui/spotlight/SpotlightContainer";
import { TestUtils } from "@/lib/test";
import { act, fireEvent, screen, waitFor } from "@testing-library/react";

const CARD_WIDTH = 300;
const CARD_HEIGHT = 200;

describe("SpotlightCard", () => {
  const renderCard = () => {
    TestUtils.getRenderWithAllProvidersFn()(
      <SpotlightContainer>
        {(animations) => (
          <SpotlightCard animations={animations} width="300px">
            Card content
          </SpotlightCard>
        )}
      </SpotlightContainer>,
    );
    const content = screen.getByText("Card content");
    return { content, tiltedElement: content.parentElement as HTMLElement };
  };

  const moveMouse = (element: HTMLElement, clientX: number, clientY: number) =>
    fireEvent.pointerMove(element, { pointerType: "mouse", clientX, clientY });

  let reducedMotionQuery: EventTarget & { matches: boolean };

  const setReducedMotion = (matches: boolean) => {
    reducedMotionQuery.matches = matches;
    reducedMotionQuery.dispatchEvent(
      Object.assign(new Event("change"), { matches }),
    );
  };

  beforeEach(() => {
    reducedMotionQuery = Object.assign(new EventTarget(), { matches: false });
    vi.stubGlobal("matchMedia", (query: string) =>
      query === "(prefers-reduced-motion: reduce)" ? reducedMotionQuery : (
        Object.assign(new EventTarget(), { matches: false })
      ),
    );
    vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockReturnValue(
      new DOMRect(0, 0, CARD_WIDTH, CARD_HEIGHT),
    );
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it("should move the spotlight to the cursor", async () => {
    const { content, tiltedElement } = renderCard();

    moveMouse(content, 250, 50);

    await waitFor(() => {
      expect(tiltedElement.style.getPropertyValue("--spotlight-x")).toBe("250");
      expect(tiltedElement.style.getPropertyValue("--spotlight-y")).toBe("50");
      expect(tiltedElement.style.getPropertyValue("--spotlight-opacity")).toBe(
        "1",
      );
    });
  });

  it("should tilt when hovered and settle flat when the mouse leaves", async () => {
    const { content, tiltedElement } = renderCard();

    moveMouse(content, 250, 50);
    await waitFor(() => {
      expect(tiltedElement.style.transform).toMatch(/rotateX\([\d.]+deg\)/);
      expect(tiltedElement.style.transform).toMatch(/rotateY\([\d.]+deg\)/);
    });

    fireEvent.pointerOut(content, { relatedTarget: document.body });
    await waitFor(
      () => expect(tiltedElement.style.transform).not.toContain("rotate"),
      { timeout: 3000 },
    );
  });

  it("should light up without tilting when the cursor is next to the card", async () => {
    const { content, tiltedElement } = renderCard();

    moveMouse(content, CARD_WIDTH + 20, 50);

    await waitFor(() =>
      expect(tiltedElement.style.getPropertyValue("--spotlight-x")).toBe("320"),
    );
    expect(tiltedElement.style.transform).not.toContain("rotate");
  });

  it("should not tilt when the user prefers reduced motion", async () => {
    setReducedMotion(true);
    const { content, tiltedElement } = renderCard();

    moveMouse(content, 250, 50);

    await waitFor(() =>
      expect(tiltedElement.style.getPropertyValue("--spotlight-x")).toBe("250"),
    );
    expect(tiltedElement.style.transform).not.toContain("rotate");
  });

  it("should reset the tilt when reduced motion is turned on while hovering", async () => {
    const { content, tiltedElement } = renderCard();
    moveMouse(content, 250, 50);
    await waitFor(() =>
      expect(tiltedElement.style.transform).toContain("rotate"),
    );

    act(() => setReducedMotion(true));

    await waitFor(
      () => expect(tiltedElement.style.transform).not.toContain("rotate"),
      { timeout: 3000 },
    );
  });
});
