import type {
  Accent,
  ProgressData,
  QuizAttempt,
  QuizPreferences,
  SpeechSettings,
  Term,
} from './core';
import type { UpdateState } from './update';

export interface AudioInfo {
  clips: number;
  texts: number;
  source: string;
}

export interface LoadPayload {
  terms: Term[];
  progress: ProgressData;
  settings: SpeechSettings;
  storagePath: string;
  audioInfo: AudioInfo;
  persistenceError?: string | null;
}

export interface AudioResult {
  url: string | null;
  status: 'ready' | 'missing';
  matchedText?: string;
}

export interface DataChange {
  progress?: ProgressData;
  settings?: SpeechSettings;
  persistenceError?: string | null;
}

export type ProgressTransferResult =
  | { status: 'cancelled' }
  | { status: 'exported'; path: string }
  | { status: 'imported'; addedAttempts: number; totalAttempts: number };

export interface VocabAPI {
  load(): Promise<LoadPayload>;
  toggleFavorite(id: number): Promise<ProgressData>;
  updateQuizPreferences(preferences: QuizPreferences): Promise<ProgressData>;
  recordAnswer(attempt: QuizAttempt): Promise<ProgressData>;
  resetProgress(): Promise<ProgressData>;
  saveSettings(settings: SpeechSettings): Promise<SpeechSettings>;
  getAudio(text: string, accent: Accent): Promise<AudioResult>;
  showSelectionMenu(text: string): Promise<void>;
  onSelectionSpeak(callback: (text: string) => void): () => void;
  onStopAudio(callback: () => void): () => void;
  onDataChanged(callback: (change: DataChange) => void): () => void;
  openSettings(): Promise<void>;
  confirmReset(): Promise<boolean>;
  exportProgress(): Promise<ProgressTransferResult>;
  importProgress(): Promise<ProgressTransferResult>;
  windowAction(action: 'close' | 'minimize' | 'maximize'): Promise<void>;
  getUpdateState(): Promise<UpdateState>;
  checkForUpdates(): Promise<UpdateState>;
  downloadUpdate(): Promise<UpdateState>;
  installUpdate(): Promise<UpdateState>;
  cancelUpdate(): Promise<UpdateState>;
  pauseUpdate(): Promise<UpdateState>;
  setUpdateRouteMode(mode: 'auto' | 'mirror' | 'direct'): Promise<UpdateState>;
  clearUpdateCache(): Promise<UpdateState>;
  showUpdateDownload(): Promise<void>;
  showUpdateRelease(): Promise<void>;
  onUpdateChanged(callback: (state: UpdateState) => void): () => void;
}

declare global {
  interface Window {
    vocab: VocabAPI;
  }
}

export {};
