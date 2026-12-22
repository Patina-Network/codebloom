import { useDailyResetCountdown } from "@/lib/hooks/useDailyResetCountdown";
import { Group, Stack, Text } from "@mantine/core";

const pad = (value: number) => String(value).padStart(2, "0");

export default function DailyResetCountdown() {
  const { secondsLeft, resetsAt } = useDailyResetCountdown();

  const units = [
    { label: "hrs", value: Math.floor(secondsLeft / 3600) },
    { label: "min", value: Math.floor((secondsLeft % 3600) / 60) },
    { label: "sec", value: secondsLeft % 60 },
  ];

  const localResetTime = resetsAt.toLocaleTimeString("en-US", {
    hour: "numeric",
    minute: "2-digit",
    timeZoneName: "short",
  });

  return (
    <Stack align="center" gap="xs">
      <Group gap="md" role="timer" aria-label="Time until the next challenge">
        {units.map(({ label, value }) => (
          <Group key={label} gap={4} align="baseline">
            <Text
              fz={32}
              fw={700}
              lh={1.2}
              c="patina.4"
              style={{ fontVariantNumeric: "tabular-nums" }}
            >
              {pad(value)}
            </Text>
            <Text size="xs" c="dimmed">
              {label}
            </Text>
          </Group>
        ))}
      </Group>
      <Text size="xs" c="dimmed">
        Resets daily at {localResetTime}
      </Text>
    </Stack>
  );
}
