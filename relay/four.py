"""Server-authoritative two-player grid games."""
from dataclasses import dataclass, field
from secrets import SystemRandom
from threading import Lock
from time import monotonic
from typing import ClassVar
from uuid import uuid4


@dataclass
class Match:
    width: ClassVar[int] = 7
    height: ClassVar[int] = 6
    winning_length: ClassVar[int] = 4
    move_action: ClassVar[str] = 'drop'
    move_field: ClassVar[str] = 'column'
    idle_lifetime: ClassVar[int] = 7200
    independent_moves: ClassVar[bool] = False
    players: tuple[str, str]
    id: str = field(default_factory=lambda: uuid4().hex)
    board: list[int] = field(init=False)
    turn: int = 1
    winner: int = 0
    state: str = 'invited'
    revision: int = 0
    updated: float = field(default_factory=monotonic)

    def __post_init__(self):
        self.board = [0] * (self.width * self.height)

    def move(self, seat, position):
        if self.state != 'playing' or self.turn != seat:
            raise ValueError('Сейчас ход соперника')
        row, column = self.coordinates(position)
        self.board[row * self.width + column] = seat
        if any(self.line(row, column, dy, dx, seat) + self.line(row, column, -dy, -dx, seat) + 1 >= self.winning_length
               for dy, dx in ((0, 1), (1, 0), (1, 1), (1, -1))):
            self.state, self.winner = 'finished', seat
        elif all(self.board):
            self.state = 'finished'
        else:
            self.turn = 3 - seat

    def coordinates(self, column):
        if type(column) is not int or not 0 <= column < self.width:
            raise ValueError('Выберите столбец')
        for row in range(self.height - 1, -1, -1):
            if not self.board[row * self.width + column]:
                return row, column
        raise ValueError('Столбец заполнен')

    def line(self, row, column, dy, dx, seat):
        count = 0
        row, column = row + dy, column + dx
        while 0 <= row < self.height and 0 <= column < self.width and self.board[row * self.width + column] == seat:
            count += 1
            row, column = row + dy, column + dx
        return count

    def view(self, actor):
        seat = self.players.index(actor) + 1
        return dict(id=self.id, peer=self.players[2-seat], board=self.board.copy(),
                    seat=seat, turn=self.turn, winner=self.winner, state=self.state, revision=self.revision)


class TicTacToeMatch(Match):
    width = height = winning_length = 3
    move_action = 'play'
    move_field = 'cell'

    def coordinates(self, cell):
        if type(cell) is not int or not 0 <= cell < len(self.board):
            raise ValueError('Выберите клетку')
        if self.board[cell]:
            raise ValueError('Клетка занята')
        return divmod(cell, self.width)


class SeaBattleMatch(Match):
    width = height = 6
    move_action = 'fire'
    move_field = 'cell'
    lengths = (3, 2, 2, 1)

    def __post_init__(self):
        self.fleets = [[0] * (self.width * self.height) for _ in self.players]
        self.shots = (set(), set())
        self.wants_setup = False
        self.ready = [False, False]

    def accept(self, manual):
        if self.wants_setup and manual:
            self.state = 'setup'
        else:
            rng = SystemRandom()
            self.fleets = [self.place_fleet(rng) for _ in self.players]
            self.state = 'playing'

    def ship_tiles(self, sea, cell, vertical, length):
        row, col = divmod(cell, self.width)
        if (row + length > self.height if vertical else col + length > self.width):
            return []
        step = self.width if vertical else 1
        pieces = [cell + part * step for part in range(length)]
        return [] if any(sea[tile] for tile in pieces) else pieces

    def place_fleet(self, rng):
        sea = [0] * (self.width * self.height)
        for ship, length in enumerate(self.lengths, 1):
            spots = []
            for cell in range(len(sea)):
                for vertical in ((False, True) if length > 1 else (False,)):
                    pieces = self.ship_tiles(sea, cell, vertical, length)
                    if pieces:
                        spots.append(pieces)
            for tile in rng.choice(spots):
                sea[tile] = ship
        return sea

    def confirm_fleet(self, seat, placements):
        if type(placements) is not list or len(placements) != len(self.lengths):
            raise ValueError('Расставьте весь флот')
        sea = [0] * (self.width * self.height)
        for ship, (code, length) in enumerate(zip(placements, self.lengths), 1):
            if type(code) is not int or not 0 <= code < 2 * len(sea):
                raise ValueError('Корабль вне поля')
            cell, vertical = divmod(code, 2)
            tiles = self.ship_tiles(sea, cell, vertical, length)
            if not tiles:
                raise ValueError('Корабли должны помещаться на поле и не перекрываться')
            for tile in tiles:
                sea[tile] = ship
        side = seat - 1
        if self.ready[side] and sea == self.fleets[side] and self.state in ('setup', 'playing'):
            return False
        if self.state != 'setup' or self.ready[side]:
            raise ValueError('Расстановка уже завершена')
        self.fleets[side] = sea
        self.ready[side] = True
        if all(self.ready):
            self.state = 'playing'
        return True

    def move(self, seat, cell):
        if self.state != 'playing' or self.turn != seat:
            raise ValueError('Сейчас ход соперника')
        opponent = 2 - seat
        fleet, shots = self.fleets[opponent], self.shots[opponent]
        if type(cell) is not int or not 0 <= cell < len(fleet):
            raise ValueError('Выберите координаты выстрела')
        if cell in shots:
            raise ValueError('Вы уже стреляли в эту клетку')
        shots.add(cell)
        if all(ship == 0 or tile in shots for tile, ship in enumerate(fleet)):
            self.state, self.winner = 'finished', seat
        else:
            self.turn = 3 - seat

    def fleet_view(self, side, own):
        fleet, shots = self.fleets[side], self.shots[side]
        intact = {ship for tile, ship in enumerate(fleet) if tile not in shots}
        view = []
        for tile, ship in enumerate(fleet):
            if tile not in shots:
                view.append(3 if own and ship else 0)
            elif ship == 0:
                view.append(1)
            else:
                view.append(2 if ship in intact else 4)
        return view

    def view(self, actor):
        seat = self.players.index(actor) + 1
        return dict(id=self.id, peer=self.players[2-seat], seat=seat, turn=self.turn,
                    winner=self.winner, state=self.state, board=self.fleet_view(2-seat, False),
                    fleet=self.fleet_view(seat-1, True), revision=self.revision, ready=self.ready[seat-1])


class FourGames:
    def __init__(self, operation='four', match_type=Match):
        self.operation = operation
        self.match_type = match_type
        self.lock = Lock()
        self.matches = {}

    def handle(self, room, actor, request, is_contact):
        action = request.get('action') if request.get('op') == self.operation else None
        with self.lock:
            now = monotonic()
            for key, match in list(self.matches.items()):
                if now - match.updated > (900 if match.state == 'invited' else match.idle_lifetime):
                    del self.matches[key]
            key = (room, actor)
            match = self.matches.get(key)
            result = {}
            try:
                if action == 'invite':
                    target = request.get('target')
                    if not is_contact or target == actor:
                        raise ValueError('Выберите контакт из MAX')
                    other = self.matches.get((room, target))
                    if any(m and m.state != 'finished' for m in (match, other)):
                        raise ValueError('Один из игроков уже участвует в партии')
                    if len(self.matches) >= 2048:
                        raise ValueError('Все игровые столы заняты')
                    match = self.match_type((actor, target))
                    if isinstance(match, SeaBattleMatch):
                        match.wants_setup = request.get('fleetSetup') is True
                    self.matches[key] = self.matches[(room, target)] = match
                elif action == 'fleet' and isinstance(match, SeaBattleMatch):
                    if request.get('id') != match.id:
                        raise ValueError('Партия уже изменилась')
                    if match.confirm_fleet(match.players.index(actor) + 1, request.get('placements')):
                        match.updated = now
                        match.revision += 1
                elif action in ('accept', 'decline', 'cancel', self.match_type.move_action, 'resign', 'close'):
                    if not match or request.get('id') != match.id:
                        raise ValueError('Партия уже изменилась')
                    check_revision = action != self.match_type.move_action or not match.independent_moves
                    if check_revision and 'revision' in request and request['revision'] != match.revision:
                        raise ValueError('Партия уже изменилась')
                    seat = match.players.index(actor) + 1
                    if action == 'accept' and match.state == 'invited' and seat == 2:
                        if isinstance(match, SeaBattleMatch):
                            match.accept(request.get('fleetSetup') is True)
                        else:
                            match.state = 'playing'
                    elif match.state == 'invited' and ((action == 'decline' and seat == 2) or (action == 'cancel' and seat == 1)):
                        match.state = 'finished'
                        match.winner = 0
                    elif action == self.match_type.move_action:
                        match.move(seat, request.get(self.match_type.move_field))
                    elif action == 'resign' and match.state in ('setup', 'playing'):
                        match.state, match.winner = 'finished', 3 - seat
                    elif action == 'close' and match.state == 'finished':
                        del self.matches[key]
                        match = None
                    else:
                        raise ValueError('Действие недоступно')
                    if match:
                        match.updated = now
                        match.revision += 1
                elif action:
                    raise ValueError('Неизвестное действие')
            except ValueError as error:
                result['error'] = str(error)
            if match:
                result['match'] = match.view(actor)
            return result
