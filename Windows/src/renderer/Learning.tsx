import { AcademicCard, Icon } from './ui';
import { EmptyState, type QuizProps } from './quizShared';
import { QuizActive } from './QuizActive';
import { QuizSetup } from './QuizSetup';
import { QuizSummary } from './QuizSummary';
import { useQuizSession } from './useQuizSession';

export { ProgressView } from './Progress';

/** 检测页：状态与动作在 useQuizSession，三个阶段各自一个组件。 */
export function QuizView(props: QuizProps) {
    const session = useQuizSession(props);
    const { stage, error, currentQuestion } = session;
    const persistenceWarning = error ? (
        <AcademicCard className="persistence-error" >
            <Icon name="exclamationmark.triangle.fill" size={13} />
            <span>本地记录保存失败：{error}</span>
        </AcademicCard>
    ) : null;

    if (stage === 'setup') return <QuizSetup terms={props.terms} progress={props.progress} session={session} persistenceWarning={persistenceWarning} />;
    if (stage === 'summary') return <QuizSummary progress={props.progress} audio={props.audio} session={session} persistenceWarning={persistenceWarning} />;
    if (!currentQuestion) {
        return <EmptyState title="无法生成题目" message="请返回并更换练习范围。" icon="exclamationmark.triangle.fill" />;
    }
    return <QuizActive settings={props.settings} audio={props.audio} session={session} currentQuestion={currentQuestion} persistenceWarning={persistenceWarning} />;
}
