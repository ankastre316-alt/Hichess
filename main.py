# main.py - Kivy tabanlı Android Overlay with OCR Simulation
import chess
import chess.engine
import os
import time
from kivy.app import App
from kivy.uix.widget import Widget
from kivy.graphics import Rectangle, Color, Line
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.uix.label import Label
from kivy.uix.floatlayout import FloatLayout

class ChessOverlay(Widget):
    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self.engine_path = os.path.join(os.path.dirname(__file__), 'assets', 'stockfish-android-arm64')
        self.engine = None
        self.board = chess.Board()
        self.overlay_data = []
        self.labels = []
        self.last_fen = ""
        self.init_engine()
        
        # Her 1 saniyede bir ekranı kontrol et (OCR simülasyonu)
        Clock.schedule_interval(self.check_screen, 1.0)
        
    def init_engine(self):
        """Stockfish engine'i başlat"""
        try:
            if os.path.exists(self.engine_path):
                os.chmod(self.engine_path, 0o755)
                self.engine = chess.engine.SimpleEngine.popen_uci(self.engine_path)
                print("Engine başlatıldı")
            else:
                print(f"Engine bulunamadı: {self.engine_path}")
        except Exception as e:
            print(f"Engine hatası: {e}")
            
    def check_screen(self, dt):
        """Ekranı oku ve FEN çıkar (OCR Simülasyonu)"""
        # Gerçek uygulamada burada Tesseract OCR veya Lichess API kullanılacak
        # Şimdilik rastgele hamlelerle FEN değiştirerek test ediyoruz
        current_fen = self.simulate_ocr_read()
        
        if current_fen and current_fen != self.last_fen:
            self.last_fen = current_fen
            self.board.set_fen(current_fen)
            self.analyze_and_draw()
            
    def simulate_ocr_read(self):
        """OCR simülasyonu - gerçek uygulamada burası görüntü işleme olacak"""
        # Basit bir oyun simülasyonu
        moves = ["e2e4", "e7e5", "g1f3", "b8c6", "f1b5"]
        current_move_index = int(time.time()) % len(moves)
        
        # Basit bir FEN döndür (gerçek OCR buraya entegre edilecek)
        if current_move_index == 0:
            return "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        elif current_move_index == 1:
            return "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        else:
            return "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
            
    def analyze_and_draw(self):
        """Pozisyonu analiz et ve overlay'i çiz"""
        if not self.engine:
            return
            
        try:
            result = self.engine.analyse(self.board, chess.engine.Limit(time=0.5))
            moves = result['pv'][:3] if 'pv' in result else []
            
            # Önceki label'ları temizle
            for label in self.labels:
                self.remove_widget(label)
            self.labels = []
            
            self.overlay_data = []
            for move in moves:
                accuracy = self.calculate_accuracy(move)
                color = self.get_color_for_accuracy(accuracy)
                thickness = self.get_thickness_for_accuracy(accuracy)
                
                self.overlay_data.append({
                    'move': move,
                    'accuracy': accuracy,
                    'color': color,
                    'thickness': thickness
                })
                
            self.canvas.clear()
            self.draw_overlays()
            
        except Exception as e:
            print(f"Analiz hatası: {e}")
            
    def calculate_accuracy(self, move):
        if self.board.is_capture(move):
            return 0.85
        return 0.92
        
    def get_color_for_accuracy(self, accuracy):
        if accuracy >= 0.9:
            return [0, 1, 0, 1]  # Yeşil
        elif accuracy >= 0.7:
            return [1, 1, 0, 1]  # Sarı
        else:
            return [1, 0, 0, 1]  # Kırmızı
            
    def get_thickness_for_accuracy(self, accuracy):
        if accuracy >= 0.9:
            return 8
        elif accuracy >= 0.7:
            return 5
        else:
            return 3
            
    def draw_overlays(self):
        for data in self.overlay_data:
            self.draw_arrow(data['move'], data['color'], data['thickness'])
            self.draw_accuracy_label(data['move'], data['accuracy'], data['color'])
            
    def draw_arrow(self, move, color, thickness):
        from_square = move.from_square
        to_square = move.to_square
        
        start_pos = self.square_to_pixel(from_square)
        end_pos = self.square_to_pixel(to_square)
        
        with self.canvas:
            Color(*color)
            Line(points=[start_pos[0], start_pos[1], end_pos[0], end_pos[1]], 
                 width=thickness)
                 
    def draw_accuracy_label(self, move, accuracy, color):
        to_square = move.to_square
        pos = self.square_to_pixel(to_square)
        
        accuracy_text = f"{accuracy * 100:.0f}%"
        
        label = Label(
            text=accuracy_text,
            font_size=14,
            color=color,
            size_hint=(None, None),
            size=(50, 20),
            pos=(pos[0] + 10, pos[1] - 10)
        )
        self.add_widget(label)
        self.labels.append(label)
            
    def square_to_pixel(self, square_index):
        board_size = min(Window.width, Window.height) * 0.8
        square_size = board_size / 8
        
        col = square_index % 8
        row = square_index // 8
        
        x = (col * square_size) + (Window.width - board_size) / 2 + square_size / 2
        y = (row * square_size) + (Window.height - board_size) / 2 + square_size / 2
        
        return (x, y)

class LichessOverlayApp(App):
    def build(self):
        root = FloatLayout()
        overlay = ChessOverlay()
        root.add_widget(overlay)
        return root

if __name__ == '__main__':
    LichessOverlayApp().run()