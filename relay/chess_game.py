"""Server rules for TurboMobile chess. Cells and moves use the handset's a8-first order."""

from collections import Counter

from four import Match

PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING = range(1, 7)
BACK_RANK = (ROOK, KNIGHT, BISHOP, QUEEN, KING, BISHOP, KNIGHT, ROOK)
ROOK_RIGHTS = {(63, ROOK): 1, (56, ROOK): 2, (7, -ROOK): 4, (0, -ROOK): 8}


def clear(board, origin, destination):
    dx = destination % 8 - origin % 8
    dy = destination // 8 - origin // 8
    step = (dx > 0) - (dx < 0) + 8 * ((dy > 0) - (dy < 0))
    return not any(board[cell] for cell in range(origin + step, destination, step))


def attacks(board, origin, destination):
    dx = destination % 8 - origin % 8
    dy = destination // 8 - origin // 8
    x, y = abs(dx), abs(dy)
    piece = board[origin]
    match abs(piece):
        case 1:
            return x == 1 and dy == (-1 if piece > 0 else 1)
        case 2:
            return x * y == 2
        case 3:
            return x == y and clear(board, origin, destination)
        case 4:
            return min(x, y) == 0 and clear(board, origin, destination)
        case 5:
            return (x == y or min(x, y) == 0) and clear(board, origin, destination)
        case 6:
            return max(x, y) == 1
        case _:
            return False


def attacked(board, target, side):
    return any(origin != target and piece * side > 0 and attacks(board, origin, target)
               for origin, piece in enumerate(board))


def castle(board, rights, side, origin, destination, dx, dy):
    if origin != (60 if side == 1 else 4) or dy or abs(dx) != 2 or board[destination]:
        return False
    step = 1 if dx > 0 else -1
    rook = origin + (3 if step == 1 else -4)
    right = (1 if step == 1 else 2) << (0 if side == 1 else 2)
    return (rights & right and board[rook] == side * ROOK and clear(board, origin, rook)
            and not attacked(board, origin, -side) and not attacked(board, origin + step, -side))


def permitted(board, rights, ep, side, origin, destination):
    dx = destination % 8 - origin % 8
    dy = destination // 8 - origin // 8
    piece = abs(board[origin])
    if piece == PAWN:
        if abs(dx) == 1 and dy == -side:
            return board[destination] or destination == ep
        return not dx and not board[destination] and (dy == -side or (
            dy == -2 * side and origin // 8 == (6 if side == 1 else 1) and not board[origin - 8 * side]))
    if piece == KING and castle(board, rights, side, origin, destination, dx, dy):
        return True
    return attacks(board, origin, destination)


def apply(board, rights, ep, side, origin, destination, promote):
    board = board.copy()
    piece, captured = board[origin], board[destination]
    rights &= ~ROOK_RIGHTS.get((origin, piece), 0) & ~ROOK_RIGHTS.get((destination, captured), 0)
    board[origin], board[destination] = 0, promote * side if promote else piece
    if abs(piece) == PAWN and destination == ep and not captured:
        board[destination + 8 * side] = 0
    next_ep = (origin + destination) // 2 if abs(piece) == PAWN and abs(origin - destination) == 16 else -1
    if abs(piece) == KING:
        rights &= ~(3 if side == 1 else 12)
        if abs(origin - destination) == 2:
            step = 1 if destination > origin else -1
            rook = origin + (3 if step == 1 else -4)
            board[origin + step], board[rook] = board[rook], 0
    return board, rights, next_ep, abs(piece) == PAWN or bool(captured)


def options(board, castle_rights, ep, side):
    for origin, piece in enumerate(board):
        if piece * side <= 0:
            continue
        for destination, target in enumerate(board):
            if (destination == origin or target * side > 0 or abs(target) == KING
                    or not permitted(board, castle_rights, ep, side, origin, destination)):
                continue
            promotions = range(KNIGHT, QUEEN + 1) if abs(piece) == PAWN and destination // 8 in (0, 7) else (0,)
            for promote in promotions:
                next_board, *_ = apply(board, castle_rights, ep, side, origin, destination, promote)
                if not attacked(next_board, next_board.index(side * KING), -side):
                    yield origin * 64 + destination + promote * 4096


def insufficient(board):
    pieces = [(i, abs(piece)) for i, piece in enumerate(board) if piece and abs(piece) != KING]
    if any(piece not in (KNIGHT, BISHOP) for _, piece in pieces):
        return False
    if len(pieces) <= 1:
        return True
    return all(piece == BISHOP for _, piece in pieces) and len({(i // 8 + i % 8) % 2 for i, _ in pieces}) == 1


class ChessMatch(Match):
    width = height = 8
    move_action = 'play'
    move_field = 'cell'

    def __post_init__(self):
        self.board = [-p for p in BACK_RANK] + [-PAWN] * 8 + [0] * 32 + [PAWN] * 8 + list(BACK_RANK)
        self.castle_rights = 15
        self.ep = -1
        self.half_moves = 0
        self.check = False
        self.options = tuple(options(self.board, self.castle_rights, self.ep, 1))
        self.repetitions = Counter({self.position_key(): 1})

    def position_key(self):
        ep = self.ep if any(move % 64 == self.ep and abs(self.board[move // 64 % 64]) == PAWN
                            for move in self.options) else -1
        return tuple(self.board), self.turn, self.castle_rights, ep

    def move(self, seat, code):
        if self.state != 'playing' or self.turn != seat:
            raise ValueError('Сейчас ход соперника')
        if type(code) is not int or code not in self.options:
            raise ValueError('Недопустимый ход')
        origin, destination, promote = code // 64 % 64, code % 64, code // 4096
        side = 1 if seat == 1 else -1
        self.board, self.castle_rights, self.ep, reset = apply(
            self.board, self.castle_rights, self.ep, side, origin, destination, promote)
        self.half_moves = 0 if reset else self.half_moves + 1
        self.turn = 3 - seat
        self.check = attacked(self.board, self.board.index(-side * KING), side)
        self.options = tuple(options(self.board, self.castle_rights, self.ep, -side))
        key = self.position_key()
        self.repetitions[key] += 1
        if not self.options:
            self.state, self.winner = 'finished', seat if self.check else 0
        elif self.repetitions[key] >= 3 or self.half_moves >= 100 or insufficient(self.board):
            self.state = 'finished'

    def view(self, actor):
        view = super().view(actor)
        view['moves'] = self.options if self.state == 'playing' and view['seat'] == self.turn else ()
        view['check'] = self.check
        return view
