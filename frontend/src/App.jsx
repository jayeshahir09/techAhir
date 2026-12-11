import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Home } from './pages/Home';
import { HostDashboard } from './pages/HostDashboard';
import { PlayerGame } from './pages/PlayerGame';
import { Results } from './pages/Results';

export function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/host/:gameId" element={<HostDashboard />} />
        <Route path="/play/:gameId" element={<PlayerGame />} />
        <Route path="/results/:gameId" element={<Results />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
