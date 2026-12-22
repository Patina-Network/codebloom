import { useAuthQuery } from "@/lib/api/queries/auth";
import { ApiUtils } from "@/lib/api/utils";
import {
  Box,
  Container,
  Flex,
  Stack,
  Title,
  Text,
  Center,
  Image,
  Divider,
  List,
  SimpleGrid,
  Button,
} from "@mantine/core";
import { useDisclosure } from "@mantine/hooks";
import { FaDiscord } from "react-icons/fa";
import { Link } from "react-router-dom";

const schools = ApiUtils.getAllSchoolTagEnumMetadata();
const steps = [
  "Join CodeBloom with your Discord account",
  "Verify your LeetCode username during onboarding",
  "Go to Settings (profile icon > Settings) or use the button below",
  "Verify using your school's .edu email",
];

const INITIAL_SCHOOLS_COUNT = 8;

export default function SchoolSection() {
  const [showAll, { toggle }] = useDisclosure(false);

  const visibleSchools =
    showAll ? schools : schools.slice(0, INITIAL_SCHOOLS_COUNT);

  return (
    <Box pt="6rem" pb="xl" mb="xl">
      <Container size="xl">
        <Center mb="xl">
          <Title order={3} mb="2rem">
            Supported Universities & Colleges
          </Title>
        </Center>
        <Flex
          direction={{ base: "column", lg: "row" }}
          align={{ base: "center", lg: "stretch" }}
          justify="center"
          gap="3rem"
        >
          <Stack gap="xl" align="center">
            <SimpleGrid
              cols={{ base: 2, sm: 4 }}
              spacing="lg"
              verticalSpacing="xl"
            >
              {visibleSchools.map((school) => (
                <Stack key={school.apiKey} align="center" gap={8} w={140}>
                  <Image
                    src={school.icon}
                    alt={school.alt}
                    h={81}
                    w={81}
                    fit="contain"
                  />
                  <Text size="sm" fw={550} ta="center">
                    {school.name}
                  </Text>
                </Stack>
              ))}
            </SimpleGrid>
            {schools.length > INITIAL_SCHOOLS_COUNT && (
              <Button variant="default" onClick={toggle}>
                {showAll ? "Show Less" : "Show All"}
              </Button>
            )}
          </Stack>
          <Divider orientation="vertical" visibleFrom="lg" />
          <Divider w="100%" hiddenFrom="lg" />
          <Stack gap="xl" flex={1}>
            <Title order={4} c="#4cffb0" ta={{ base: "center", lg: "left" }}>
              How do I compete on my school's leaderboard?
            </Title>
            <List type="ordered" listStyleType="decimal" spacing="md">
              {steps.map((step, index) => (
                <List.Item key={index}>
                  <Text size="md">{step}</Text>
                </List.Item>
              ))}
            </List>
            <Box ta={{ base: "center", lg: "left" }}>
              <JoinLeaderboardButton />
            </Box>
          </Stack>
        </Flex>
      </Container>
    </Box>
  );
}

function JoinLeaderboardButton() {
  const { data, status } = useAuthQuery();

  if (status === "pending") {
    return <Button loading>Sign up with Discord</Button>;
  }

  const user = data?.user;

  if (!user) {
    return (
      <Button
        component={Link}
        to="/api/auth/flow/discord"
        reloadDocument
        color="#5865F2"
        leftSection={<FaDiscord size={14} />}
      >
        Sign up with Discord
      </Button>
    );
  }

  if (user.schoolEmail === null) {
    return (
      <Button component={Link} to="/settings">
        Verify your school email
      </Button>
    );
  }

  return (
    <Button component={Link} to="/leaderboard">
      View leaderboard
    </Button>
  );
}
