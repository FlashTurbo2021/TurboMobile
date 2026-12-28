"""Shared care and asynchronous arcade rounds for contacts in the same room."""

from secrets import randbelow
from time import monotonic

from four import Match


class ArcadeMatch(Match):
    move_action = 'finish'
    move_field = 'cell'
    independent_moves = True

    def __post_init__(self):
        self.board = [-1, -1]
        self.seed = randbelow(2 ** 31)

    def move(self, seat, score):
        if self.state != 'playing' or self.board[seat - 1] >= 0:
            raise ValueError('Результат уже сохранён')
        if type(score) is not int or not 0 <= score <= 512:
            raise ValueError('Недопустимый результат')
        self.board[seat - 1] = score
        if min(self.board) >= 0:
            self.state = 'finished'
            self.winner = 0 if self.board[0] == self.board[1] else 1 + self.board.index(max(self.board))

    def view(self, actor):
        view = super().view(actor)
        view['seed'] = self.seed
        if self.state == 'playing':
            view['turn'] = view['seat'] if self.board[view['seat'] - 1] == -1 else 3 - view['seat']
        return view


class PetMatch(Match):
    move_action = 'care'
    move_field = 'cell'
    idle_lifetime = 7 * 86400

    def __post_init__(self):
        self.board = [85, 75, 90, 0]
        self.checked = monotonic()
        self.last_care = -5

    def needs(self, now):
        hours = int(min(100, (now - self.checked) // 3600))
        return [max(0, self.board[0] - hours * 6), max(0, self.board[1] - hours * 4),
                max(0, self.board[2] - hours * 3), self.board[3]]

    def move(self, seat, care):
        if self.state != 'playing':
            raise ValueError('Приглашение ещё не принято')
        if type(care) is not int or not 0 <= care <= 2:
            raise ValueError('Выберите действие')
        now = monotonic()
        if now - self.last_care < 5:
            raise ValueError('Питомцу нужно немного отдохнуть')
        food, mood, energy, bond = self.needs(now)
        if care == 1 and (food < 12 or energy < 15):
            raise ValueError('Сначала покормите питомца или дайте ему отдохнуть')
        if care == 0:
            next_needs = [min(100, food + 28), mood, energy]
        elif care == 1:
            next_needs = [food - 8, min(100, mood + 30), energy - 14]
        else:
            next_needs = [food, mood, min(100, energy + 34)]
        if next_needs == [food, mood, energy]:
            raise ValueError('Выберите другое действие')
        self.board = [*next_needs, min(1000, bond + 1)]
        self.last_care = self.checked = now

    def view(self, actor):
        view = super().view(actor)
        view['board'] = self.needs(monotonic())
        if self.state == 'playing':
            view['turn'] = view['seat']
        return view
