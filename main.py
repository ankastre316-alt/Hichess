# main.py - Kivy tabanlı Android Overlay with Manual FEN Input
import chess
import chess.engine
import os
from kivy.app import App
from kivy.uix.widget import Widget
from kivy.graphics import Rectangle, Color, Line
from kivy.core.window import Window
from kivy.uix.label import Label
from kivy.uix.floatlayout import FloatLayout
from kivy.uix.textinput import TextInput
from kivy.uix.button import Button

class ChessOverlay(Widget):
    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self.engine_path = os.path.join(os.path.dirname(__file__), 'assets', 'stockfish-android-arm64')
        self.engine = None
        self.board = chess.Board()
        self.labels = []
        self.init_engine()
        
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

    def analyze_position(self, fen_string):
        """Girilen FEN'i analiz et"""
        try:
            self.board.set_fen(fen_string)
            result = self.engine.analyse(self.board, chess.engine.Limit(time=0.5))
            moves = result['pv'][:3] if 'pv' in result else []
            
            # Önceki label'ları temizle
            for label in self.labels:
                self.remove_widget(label)
            self.labels = []
            
            self.canvas.clear()
            
            for move in moves:
                accuracy = self.calculate_accuracy(move)
                color = self.get_color_for_accuracy(accuracy)
                thickness = self.get_thickness_for_accuracy(accuracy)
                
                self.draw_arrow(move, color, thickness)
                self.draw_accuracy_label(move, accuracy, color)
                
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
        
        # Overlay Widget
        self.overlay = ChessOverlay()
        root.add_widget(self.overlay)
        
        # Input Alanı (FEN girişi için)
        self.fen_input = TextInput(
            hint_text="Lichess FEN kodunu buraya yapıştır...",
            size_hint=(0.8, 0.1),
            pos_hint=(0.1, 0.1),
            multiline=False
        )
        root.add_widget(self.fen_input)
        
        # Analyze Butonu
        analyze_btn = Button(
            text="ANALYZE",
            size_hint=(0.2, 0.1),
            pos_hint=(0.9, 0.1)
        )
        analyze_btn.bind(on_press=self.on_analyze)
        root.add_widget(analyze_btn)
        
        return root

    def on_analyze(self, instance):
        fen = self.fen_input.text
        if fen:
            self.overlay.analyze_position(fen)

if __name__ == '__main__':
    LichessOverlayApp().run()
