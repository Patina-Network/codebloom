import MetricsChartSkeleton from "@/app/user/[userId]/_components/UserProfile/MetricsChart/MetricsChartSkeleton";
import Paginator from "@/components/ui/table/Paginator";
import Toast from "@/components/ui/toast/Toast";
import { useUserMetricsQuery } from "@/lib/api/queries/user";
import { theme } from "@/lib/theme";
import { AreaChart } from "@mantine/charts";
import { Box, Button, Divider, Stack, Text } from "@mantine/core";
import "@mantine/charts/styles.css";
import d from "dayjs";
import utc from "dayjs/plugin/utc";

d.extend(utc);

function fillMissingDates(
  data: { createdAt: string; points: number }[],
  startDate: string,
  endDate: string,
) {
  const filledData: { createdAt: string; points: number }[] = [];
  const dateSet = new Set(data.map((item) => item.createdAt));

  for (
    let date = d.utc(startDate);
    date <= d.utc(endDate);
    date = date.add(1, "day")
  ) {
    const dateStr = date.utc().format("MMM DD, YYYY");
    if (!dateSet.has(dateStr)) {
      filledData.push({ createdAt: dateStr, points: 0 });
    } else {
      const item = data.find((d) => d.createdAt === dateStr);
      if (item) {
        filledData.push(item);
      }
    }
  }

  return filledData;
}

export default function MetricsChart({ userId }: { readonly userId: string }) {
  const {
    data,
    status,
    isPlaceholderData,
    page,
    goBack,
    goForward,
    goTo,
    pageSize,
    windowStart,
    windowEnd,
    firstMetricDate,
    firstMetricStatus,
    refetchFirstMetric,
  } = useUserMetricsQuery({
    userId,
  });

  if (
    status === "pending" ||
    firstMetricStatus === "pending" ||
    isPlaceholderData
  ) {
    return <MetricsChartSkeleton />;
  }

  if (status === "error") {
    return (
      <Toast message="Sorry, something went wrong. Please try again later." />
    );
  }

  if (firstMetricStatus === "error") {
    return (
      <Stack align="center" gap="xs">
        <Text>Sorry, we couldn't load your metric history.</Text>
        <Button onClick={() => refetchFirstMetric()}>Retry</Button>
      </Stack>
    );
  }

  if (!data.success) {
    return <Toast message={data.message} />;
  }

  const userMetrics = data.payload;
  const pageData = userMetrics.items.map((item) => {
    return {
      ...item,
      createdAt: d(item.createdAt).utc().format("MMM DD, YYYY"),
    };
  });

  const pageCount = Math.ceil(
    (d
      .utc()
      .startOf("day")
      .diff(d.utc(firstMetricDate).startOf("day"), "days") +
      1) /
      pageSize,
  );
  const filledData = fillMissingDates(pageData, windowStart, windowEnd);

  return (
    <>
      <Divider w={"70%"} />
      <Box w={"90%"}>
        <AreaChart
          h={250}
          data={filledData}
          dataKey="createdAt"
          data-testId={`metrics-area-chart ${pageData[0]?.createdAt} pages${userMetrics?.pages ?? 0} hasNextPage${userMetrics?.hasNextPage ?? false}`}
          series={[
            { name: "points", label: "Points", color: theme.colors.patina[4] },
          ]}
          curveType="monotone"
          tickLine="none"
          gridAxis="xy"
        />
      </Box>
      <Paginator
        pages={pageCount}
        currentPage={page}
        hasNextPage={page < pageCount}
        goBack={goBack}
        goForward={goForward}
        goTo={goTo}
      />
    </>
  );
}
