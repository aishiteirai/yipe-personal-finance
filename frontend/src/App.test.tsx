import { render, screen } from '@testing-library/react';
import App from './App';

describe('App', () => {
  it('mostra a barra de abas com as cinco seções', async () => {
    render(<App />);
    for (const label of ['Início', 'Extrato', 'Lançar', 'Faturas', 'Mais']) {
      expect(await screen.findByText(label, { selector: 'ion-label' })).toBeInTheDocument();
    }
  });

  it('abre na tela Início', async () => {
    render(<App />);
    expect(await screen.findByRole('heading', { name: 'Início' })).toBeInTheDocument();
  });
});
