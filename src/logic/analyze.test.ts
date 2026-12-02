import { analyzeTrack } from './analyze';
import { simulate } from './simulate';

describe('analyzeTrack', () => {
  it('drops more than a full circle at town speed (car park), keeps a ramp loop', () => {
    const lap = simulate([
      { kind: 'straight', length: 300, speedKmh: 40 },
      { kind: 'arc', radius: 40, angle: -440, speedKmh: 20 },
      { kind: 'straight', length: 300, speedKmh: 40 },
    ]);
    expect(analyzeTrack(lap, 'normal').curves.filter((c) => c.angle > 360)).toHaveLength(0);

    const ramp = simulate([
      { kind: 'straight', length: 300, speedKmh: 60 },
      { kind: 'arc', radius: 40, angle: 280, speedKmh: 35 },
      { kind: 'straight', length: 300, speedKmh: 60 },
    ]);
    const big = analyzeTrack(ramp, 'normal').curves.filter((c) => c.angle > 250);
    expect(big).toHaveLength(1);
    expect(big[0].dir).toBe('R');
  });
});
