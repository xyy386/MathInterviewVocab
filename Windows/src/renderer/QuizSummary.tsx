import { Icon, Metric } from './ui';
import type { PersistenceWarning, QuizProps } from './quizShared';
import type { QuizSession } from './useQuizSession';

// 一轮检测结束后的结果页：正确率评语、再来一轮与错题复习入口。
export function QuizSummary({ progress, audio, session, persistenceWarning }: Pick<QuizProps, 'progress' | 'audio'> & {
    session: QuizSession; persistenceWarning: PersistenceWarning;
}) {
    const { answeredCount, correctCount, starting, saving, startQuiz, setStage } = session;
    const accuracy = answeredCount ? Math.round(correctCount / answeredCount * 100) : 0;
    const result = answeredCount === 0
        ? { title: '准备好后再开始', icon: 'pause.circle.fill', color: 'var(--blue)' }
        : accuracy >= 90
            ? { title: '掌握得很扎实', icon: 'checkmark.seal.fill', color: 'var(--green)' }
            : accuracy >= 70
                ? { title: '再复习一轮就更稳了', icon: 'chart.line.uptrend.xyaxis', color: 'var(--blue)' }
                : { title: '从错题开始巩固', icon: 'arrow.counterclockwise.circle.fill', color: 'var(--red)' };
    return (
        <main className="scroll-surface learning-view" data-testid="quiz-summary">
            <div className="reading-column quiz-summary">
                <div className="summary-symbol" style={{ color: result.color }}><Icon name={result.icon} size={58} /></div>
                <header className="summary-heading">
                    <h1>{result.title}</h1>
                    <p>{answeredCount === 0 ? '本轮尚未作答' : `本轮完成 ${answeredCount} 题`}</p>
                </header>
                <div className="summary-metrics">
                    <Metric value={String(correctCount)} label="答对" color="var(--green)" />
                    <Metric value={String(Math.max(0, answeredCount - correctCount))} label="答错" color="var(--red)" />
                    <Metric value={`${accuracy}%`} label="正确率" color="var(--blue)" />
                </div>
                <div className="summary-actions">
                    <button type="button" className="primary-button" onClick={() => void startQuiz()} disabled={starting || saving} data-testid="restart-quiz">
                        <Icon name="arrow.clockwise" size={13} />再来一轮
                    </button>
                    {progress.wrongIDs.length > 0 && (
                        <button type="button" className="secondary-button" disabled={starting || saving}
                            onClick={() => void startQuiz({ scope: 'mistakes' })}>
                            <Icon name="arrow.counterclockwise" size={13} />复习当前错题（{progress.wrongIDs.length}）
                        </button>
                    )}
                    <button type="button" className="link-button" onClick={() => { audio.stop(); setStage('setup'); }}>返回设置</button>
                </div>
                {persistenceWarning}
            </div>
        </main>
    );
}
