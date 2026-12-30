use std::{
    collections::VecDeque,
    time::{Duration, Instant},
};

enum Mode {
    Closed(VecDeque<Sample>),
    Open(Instant),
    Trial {
        pending: usize,
        results: Vec<Sample>,
    },
}

#[derive(Clone, Copy)]
struct Sample {
    failure: bool,
    slow: bool,
}

pub(super) struct Breaker {
    mode: Mode,
    generation: u64,
    window: usize,
    minimum: usize,
    percent: usize,
    slow: Duration,
    open_for: Duration,
    trial: usize,
}

impl Breaker {
    pub(super) fn new(
        window: usize,
        minimum: usize,
        percent: usize,
        slow: Duration,
        open_for: Duration,
        trial: usize,
    ) -> Self {
        Self {
            mode: Mode::Closed(VecDeque::new()),
            generation: 0,
            window,
            minimum,
            percent,
            slow,
            open_for,
            trial,
        }
    }

    pub(super) fn allow(&mut self, now: Instant) -> Option<u64> {
        if let Mode::Open(since) = self.mode {
            if now.duration_since(since) < self.open_for {
                return None;
            }
            self.change(Mode::Trial {
                pending: 0,
                results: Vec::new(),
            });
        }
        if let Mode::Trial { pending, results } = &mut self.mode {
            if *pending + results.len() >= self.trial {
                return None;
            }
            *pending += 1;
        }
        Some(self.generation)
    }

    pub(super) fn saturated(&mut self, generation: u64) {
        if generation == self.generation
            && let Mode::Trial { pending, .. } = &mut self.mode
        {
            *pending -= 1;
        }
    }

    pub(super) fn finish(&mut self, generation: u64, started: Instant, failure: bool) {
        if generation != self.generation {
            return;
        }
        let now = Instant::now();
        let sample = Sample {
            failure,
            slow: now.duration_since(started) >= self.slow,
        };
        let (failure, slow, count, trial) = match &mut self.mode {
            Mode::Closed(samples) => {
                if samples.len() >= self.window {
                    samples.pop_front();
                }
                samples.push_back(sample);
                if samples.len() < self.minimum {
                    return;
                }
                (
                    samples.iter().filter(|s| s.failure).count(),
                    samples.iter().filter(|s| s.slow).count(),
                    samples.len(),
                    false,
                )
            }
            Mode::Trial { pending, results } => {
                *pending -= 1;
                results.push(sample);
                if results.len() < self.trial {
                    return;
                }
                (
                    results.iter().filter(|s| s.failure).count(),
                    results.iter().filter(|s| s.slow).count(),
                    results.len(),
                    true,
                )
            }
            Mode::Open(_) => return,
        };
        if failure * 100 >= count * self.percent || slow * 100 >= count * self.percent {
            self.change(Mode::Open(now));
        } else if trial {
            self.change(Mode::Closed(VecDeque::new()));
        }
    }

    fn change(&mut self, mode: Mode) {
        let state = match mode {
            Mode::Closed(_) => "CLOSED",
            Mode::Open(_) => "OPEN",
            Mode::Trial { .. } => "HALF_OPEN",
        };
        self.generation += 1;
        self.mode = mode;
        tracing::warn!(circuit_state = state, "회원 조회 서킷 상태가 바뀌었습니다");
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn breaker() -> Breaker {
        Breaker {
            mode: Mode::Closed(VecDeque::new()),
            generation: 0,
            window: 4,
            minimum: 2,
            percent: 50,
            slow: Duration::from_secs(2),
            open_for: Duration::from_secs(10),
            trial: 2,
        }
    }

    #[test]
    fn slow_calls_alone_open_the_circuit_and_trials_restore_it() {
        let mut breaker = breaker();
        let now = Instant::now();
        let first = breaker.allow(now).unwrap();
        breaker.finish(first, now, false);
        let second = breaker.allow(now).unwrap();
        breaker.finish(second, now - Duration::from_secs(3), false);
        assert!(breaker.allow(now).is_none());

        let recovery = now + Duration::from_secs(11);
        let first_trial = breaker.allow(recovery).unwrap();
        let second_trial = breaker.allow(recovery).unwrap();
        assert!(breaker.allow(recovery).is_none());
        breaker.finish(first_trial, now, false);
        assert!(breaker.allow(recovery).is_none());
        breaker.finish(second_trial, now, false);
        assert!(matches!(breaker.mode, Mode::Closed(_)));
        assert!(breaker.allow(recovery).is_some());
    }

    #[test]
    fn saturated_trial_does_not_consume_a_trial_or_count_as_failure() {
        let mut breaker = breaker();
        let now = Instant::now();
        breaker.mode = Mode::Open(now - Duration::from_secs(11));
        let rejected = breaker.allow(now).unwrap();
        breaker.saturated(rejected);
        assert!(breaker.allow(now).is_some());
        assert!(breaker.allow(now).is_some());
        assert!(breaker.allow(now).is_none());
    }
}
