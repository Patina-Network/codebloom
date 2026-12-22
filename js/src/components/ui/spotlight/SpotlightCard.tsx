import CodebloomCard, {
  CodebloomCardProps,
} from "@/components/ui/CodebloomCard";
import classes from "@/components/ui/spotlight/SpotlightCard.module.css";
import { SpotlightAnimations } from "@/components/ui/spotlight/SpotlightContainer";
import { Box } from "@mantine/core";
import { useReducedMotion } from "@mantine/hooks";
import { motion, useSpring, useTransform } from "motion/react";
import { CSSProperties, ReactNode, useRef } from "react";

const MAX_TILT_DEGREES = 6;
const TILT_SPRING = { stiffness: 250, damping: 25 };

interface SpotlightCardProps extends CodebloomCardProps {
  animations: SpotlightAnimations;
  width: CSSProperties["width"];
  children: ReactNode;
}

export default function SpotlightCard({
  animations: { pointerX, pointerY, isActive },
  width,
  children,
  ...props
}: Readonly<SpotlightCardProps>) {
  const containerRef = useRef<HTMLDivElement>(null);
  const shouldReduceMotion = useReducedMotion();

  const position = useTransform(() => {
    const clientX = pointerX.get();
    const clientY = pointerY.get();
    const isPointerInside = isActive.get() === 1;
    const rect = containerRef.current?.getBoundingClientRect();
    if (!rect) return { x: 0, y: 0, tiltX: 0, tiltY: 0 };

    const x = clientX - rect.left;
    const y = clientY - rect.top;
    const isHovered =
      isPointerInside &&
      x >= 0 &&
      x <= rect.width &&
      y >= 0 &&
      y <= rect.height;

    if (!isHovered || shouldReduceMotion) return { x, y, tiltX: 0, tiltY: 0 };

    return {
      x,
      y,
      tiltX: (1 - (2 * y) / rect.height) * MAX_TILT_DEGREES,
      tiltY: ((2 * x) / rect.width - 1) * MAX_TILT_DEGREES,
    };
  });

  const x = useTransform(position, (p) => p.x);
  const y = useTransform(position, (p) => p.y);
  const rotateX = useSpring(
    useTransform(position, (p) => p.tiltX),
    TILT_SPRING,
  );
  const rotateY = useSpring(
    useTransform(position, (p) => p.tiltY),
    TILT_SPRING,
  );

  const spotlightVariables = {
    "--spotlight-x": x,
    "--spotlight-y": y,
    "--spotlight-opacity": isActive,
  };

  return (
    <Box ref={containerRef} w={width} maw={"100%"}>
      <motion.div
        style={{
          height: "100%",
          transformPerspective: 1000,
          rotateX,
          rotateY,
          ...spotlightVariables,
        }}
      >
        <CodebloomCard {...props} className={classes.card}>
          {children}
        </CodebloomCard>
      </motion.div>
    </Box>
  );
}
