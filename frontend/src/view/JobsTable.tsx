import { memo } from 'react';
import type { Job, Progress, ProgressState } from '../match/scene';
import { BotLabel } from '../bot/BotMark';

const STATE_TEXTS: Record<ProgressState, string> = {
  open: 'open',
  completed: 'completed',
  missed: 'missed',
  abandoned: 'given up, bankrupt',
};

interface Props {
  readonly jobs: ReadonlyMap<number, Job>;
  readonly botCount: number;
}

export function JobsTable({ jobs, botCount }: Props) {
  const seats = Array.from({ length: botCount }, (_, index) => index + 1);
  return (
    <div className="scroll">
      <table>
        <caption>Jobs: slices won of the size, per bot</caption>
        <thead>
          <tr>
            <th scope="col">Job</th>
            <th scope="col">Size</th>
            <th scope="col">Deadline</th>
            <th scope="col">Reward</th>
            {seats.map((seat) => (
              <th key={seat} scope="col">
                <BotLabel seat={seat} />
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {[...jobs.values()].reverse().map((job) => (
            <JobRow key={job.id} job={job} botCount={botCount} />
          ))}
        </tbody>
      </table>
    </div>
  );
}

const JobRow = memo(function JobRow({
  job,
  botCount,
}: {
  readonly job: Job;
  readonly botCount: number;
}) {
  return (
    <tr>
      <th scope="row">{job.id}</th>
      <td>{job.size}</td>
      <td>{job.deadline}</td>
      <td>{job.reward}</td>
      {Array.from({ length: botCount }, (_, index) => (
        <td key={index}>
          {describe(
            job.progress.find((each) => each.seat === index + 1),
            job.size,
          )}
        </td>
      ))}
    </tr>
  );
});

function describe(progress: Progress | undefined, size: number): string {
  if (!progress) return '-';
  return `${String(progress.slicesWon)} of ${String(size)}, ${STATE_TEXTS[progress.state]}`;
}
