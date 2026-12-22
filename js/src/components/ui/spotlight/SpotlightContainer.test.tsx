import SpotlightContainer, {
  SpotlightAnimations,
} from "@/components/ui/spotlight/SpotlightContainer";
import { TestUtils } from "@/lib/test";
import { fireEvent, screen } from "@testing-library/react";

describe("SpotlightContainer", () => {
  let animations: SpotlightAnimations;

  beforeEach(() => {
    TestUtils.getRenderWithAllProvidersFn()(
      <SpotlightContainer>
        {(values) => {
          animations = values;
          return <div data-testid="child" />;
        }}
      </SpotlightContainer>,
    );
  });

  it("should be inactive before the mouse enters", () => {
    expect(animations.isActive.get()).toBe(0);
  });

  it("should follow the mouse", () => {
    fireEvent.pointerMove(screen.getByTestId("child"), {
      pointerType: "mouse",
      clientX: 120,
      clientY: 80,
    });

    expect(animations.pointerX.get()).toBe(120);
    expect(animations.pointerY.get()).toBe(80);
    expect(animations.isActive.get()).toBe(1);
  });

  it("should ignore touch input", () => {
    fireEvent.pointerMove(screen.getByTestId("child"), {
      pointerType: "touch",
      clientX: 120,
      clientY: 80,
    });

    expect(animations.pointerX.get()).toBe(0);
    expect(animations.isActive.get()).toBe(0);
  });

  it("should deactivate when the mouse leaves", () => {
    const child = screen.getByTestId("child");
    fireEvent.pointerMove(child, { pointerType: "mouse" });
    expect(animations.isActive.get()).toBe(1);

    fireEvent.pointerOut(child, { relatedTarget: document.body });

    expect(animations.isActive.get()).toBe(0);
  });
});
