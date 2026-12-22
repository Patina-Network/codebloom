import { Box } from "@mantine/core";
import { MotionValue, useMotionValue } from "motion/react";
import { PointerEvent, ReactNode } from "react";

export interface SpotlightAnimations {
  pointerX: MotionValue<number>;
  pointerY: MotionValue<number>;
  isActive: MotionValue<number>;
}

interface SpotlightContainerProps {
  children: (animations: SpotlightAnimations) => ReactNode;
}

export default function SpotlightContainer({
  children,
}: Readonly<SpotlightContainerProps>) {
  const pointerX = useMotionValue(0);
  const pointerY = useMotionValue(0);
  const isActive = useMotionValue(0);

  const handlePointerMove = (e: PointerEvent<HTMLDivElement>) => {
    if (e.pointerType !== "mouse") return;

    pointerX.set(e.clientX);
    pointerY.set(e.clientY);
    isActive.set(1);
  };

  return (
    <Box
      onPointerMove={handlePointerMove}
      onPointerLeave={() => isActive.set(0)}
    >
      {children({ pointerX, pointerY, isActive })}
    </Box>
  );
}
