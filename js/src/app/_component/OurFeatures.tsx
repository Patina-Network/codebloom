import DailyResetCountdown from "@/app/_component/DailyResetCountdown";
import SpotlightCard from "@/components/ui/spotlight/SpotlightCard";
import SpotlightContainer, {
  SpotlightAnimations,
} from "@/components/ui/spotlight/SpotlightContainer";
import { Button, Center, Flex, Image, Stack, Text, Title } from "@mantine/core";
import { ReactNode } from "react";
import { Link } from "react-router-dom";

export default function OurFeatures() {
  return (
    <>
      <Title order={3} ta="center" mb="xl">
        Explore Our Features
      </Title>
      <SpotlightContainer>
        {(animations) => (
          <Flex
            direction={{ base: "column", md: "row" }}
            align={{ base: "center", md: "stretch" }}
            justify="center"
            gap="lg"
          >
            <FeatureCard title="Submission Points" animations={animations}>
              <Text>The harder the question, the bigger the bloom.</Text>
              <Center h={72}>
                <Image src="/logo.png" alt="CodeBloom logo" h={64} w="auto" />
              </Center>
              <Text>
                We use a formula to calculate your score that takes difficulty,
                acceptance rate, and more into consideration.
              </Text>
            </FeatureCard>
            <FeatureCard title="Daily Challenge" animations={animations}>
              <Text>
                Solve LeetCode's daily question before time runs out. Sync your
                submission in time to earn a bonus multiplier on your points!
              </Text>
              <Center flex={1}>
                <DailyResetCountdown />
              </Center>
            </FeatureCard>
            <FeatureCard title="Leaderboard System" animations={animations}>
              <Text>
                Track your LeetCode progress against fellow members. See how you
                rank on the current leaderboard. The top five users are
                displayed above!
              </Text>
              <Center flex={1}>
                <Button component={Link} to="/leaderboard" variant="light">
                  View leaderboard
                </Button>
              </Center>
            </FeatureCard>
          </Flex>
        )}
      </SpotlightContainer>
    </>
  );
}

function FeatureCard({
  title,
  animations,
  children,
}: Readonly<{
  title: string;
  animations: SpotlightAnimations;
  children: ReactNode;
}>) {
  return (
    <SpotlightCard animations={animations} width="325px" padding="lg">
      <Stack h="100%" gap="md" ta="center">
        <Title order={4} mb="xs">
          {title}
        </Title>
        {children}
      </Stack>
    </SpotlightCard>
  );
}
